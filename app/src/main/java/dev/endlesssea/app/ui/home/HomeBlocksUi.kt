package dev.endlesssea.app.ui.home

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.endlesssea.app.i18n.t
import dev.endlesssea.app.ui.components.GlassCard
import dev.endlesssea.app.ui.components.ReorderableColumn

/**
 * §tranche2 (ES-032/033/034/035) — blocs d'accueil et leur éditeur.
 * §restes-t2 : réordonnancement par glisser-déposer (appui long sur la
 * poignée, composant partagé [ReorderableColumn]) **et** flèches
 * conservées comme repli accessible.
 */

@Composable
internal fun HomeShortcutsBlock(
    onSearch: () -> Unit,
    onCalendar: () -> Unit,
    onDownloads: () -> Unit,
    onForYou: () -> Unit,
    onHistory: () -> Unit,
    onExtensions: () -> Unit,
    onSettings: () -> Unit,
) {
    val shortcuts = listOf(
        Triple(Icons.Filled.Search, "Recherche", onSearch),
        Triple(Icons.Filled.CalendarMonth, "Calendrier", onCalendar),
        Triple(Icons.Filled.Download, "Téléchargements", onDownloads),
        Triple(Icons.Filled.AutoAwesome, "Pour vous", onForYou),
        Triple(Icons.Filled.History, "Historique", onHistory),
        Triple(Icons.Filled.Extension, "Extensions", onExtensions),
        Triple(Icons.Filled.Settings, "Réglages", onSettings),
    )
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
            .testTag("home_block_shortcuts"),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        shortcuts.forEach { (icon, label, action) ->
            Surface(
                modifier = Modifier.clip(RoundedCornerShape(18.dp))
                    .clickable(onClick = action)
                    .testTag("home_shortcut_$label"),
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.78f),
                contentColor = MaterialTheme.colorScheme.onSurface,
            ) {
                Row(
                    Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(icon, contentDescription = null, Modifier.size(18.dp),
                        tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(7.dp))
                    Text(t(label), style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold, maxLines = 1)
                }
            }
        }
    }
}

@Composable
private fun HomeInfoBlock(
    icon: ImageVector,
    title: String,
    subtitle: String,
    buttonLabel: String,
    testTag: String,
    onOpen: () -> Unit,
) {
    GlassCard(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).testTag(testTag),
        cornerRadius = 22.dp,
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            ) {
                Icon(icon, contentDescription = null,
                    Modifier.padding(10.dp).size(24.dp))
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(t(title), style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold, maxLines = 1,
                    overflow = TextOverflow.Ellipsis)
                Text(subtitle, style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            Spacer(Modifier.width(8.dp))
            Button(onClick = onOpen) { Text(t(buttonLabel), maxLines = 1) }
        }
    }
}

@Composable
internal fun HomeCalendarBlock(onOpen: () -> Unit) {
    HomeInfoBlock(
        icon = Icons.Filled.CalendarMonth,
        title = "Calendrier",
        subtitle = t("Prochaines sorties de vos séries suivies."),
        buttonLabel = "Ouvrir",
        testTag = "home_block_calendar",
        onOpen = onOpen,
    )
}

@Composable
internal fun HomeDownloadsBlock(
    active: Int,
    completed: Int,
    titles: List<String>,
    onOpen: () -> Unit,
) {
    val subtitle = when {
        active > 0 -> "$active en cours · $completed terminé(s)" +
            titles.firstOrNull()?.let { " · $it" }.orEmpty()
        completed > 0 -> "$completed titre(s) disponible(s) hors ligne" +
            titles.firstOrNull()?.let { " · $it" }.orEmpty()
        else -> t("Aucun téléchargement pour le moment.")
    }
    HomeInfoBlock(
        icon = Icons.Filled.Download,
        title = "Téléchargements",
        subtitle = subtitle,
        buttonLabel = "Ouvrir",
        testTag = "home_block_downloads",
        onOpen = onOpen,
    )
}

/**
 * Section de l'éditeur d'accueil : blocs (flèches + interrupteur),
 * collections locales et recherches sauvegardées (création/suppression).
 * Aucun contenu par défaut : les formulaires partent vides et les boutons
 * de création depuis favoris/récents n'apparaissent que si ces listes
 * existent réellement.
 */
@Composable
internal fun HomeBlocksEditorSection(
    blocks: List<HomeBlockPref>,
    collections: List<HomeCollection>,
    savedSearches: List<HomeSavedSearch>,
    favoritesCount: Int,
    recentCount: Int,
    onMoveBlock: (HomeBlockKind, Int) -> Unit,
    onMoveBlockTo: (HomeBlockKind, Int) -> Unit = { _, _ -> },
    onSetBlockEnabled: (HomeBlockKind, Boolean) -> Unit,
    onCreateCollection: (String, Boolean) -> Unit,
    onCreateLivingCollection: (String, HomeCollectionRule) -> Unit = { _, _ -> },
    /** Valeurs de règle présentes localement (catégorie/genre/statut). */
    availableRuleValues: Map<String, List<String>> = emptyMap(),
    onDeleteCollection: (String) -> Unit,
    onSetCollectionEnabled: (String, Boolean) -> Unit,
    onDuplicateCollection: (String) -> Unit = {},
    libraryPool: List<LivingCandidate> = emptyList(),
    onAddSavedSearch: (String) -> Unit,
    onDeleteSavedSearch: (String) -> Unit,
    onSetSavedSearchEnabled: (String, Boolean) -> Unit,
    onRefreshSavedSearches: () -> Unit,
) {
    var collectionName by remember { mutableStateOf("") }
    var searchQuery by remember { mutableStateOf("") }
    var ruleKind by remember { mutableStateOf("genre") }
    var ruleValue by remember { mutableStateOf("") }
    var visibleCollections by remember(collections.size) {
        mutableStateOf(minOf(6, collections.size))
    }

    Spacer(Modifier.height(14.dp))
    Text(t("Blocs de l'accueil"), style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold)
    Text(
        t("Ordre et visibilité des blocs. Appui long sur la poignée pour glisser, flèches en repli. Un bloc vide ne s'affiche pas."),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    val sortedBlocks = blocks.sortedBy { it.order }
    ReorderableColumn(
        items = sortedBlocks,
        key = { it.kind.id },
        onMove = { from, to ->
            sortedBlocks.getOrNull(from)?.let { onMoveBlockTo(it.kind, to) }
        },
    ) { block, index, dragging, handle ->
        Row(
            Modifier.fillMaxWidth()
                .then(
                    if (dragging) {
                        Modifier.clip(RoundedCornerShape(12.dp))
                    } else {
                        Modifier
                    },
                ),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                Icons.Filled.Menu,
                contentDescription = t("Glisser pour réordonner"),
                modifier = handle.testTag("home_block_drag_${block.kind.id}"),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                t(block.kind.label),
                Modifier.weight(1f),
                style = MaterialTheme.typography.bodyLarge, maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            androidx.compose.material3.IconButton(
                enabled = index > 0,
                onClick = { onMoveBlock(block.kind, -1) },
                modifier = Modifier.testTag("home_block_up_${block.kind.id}"),
            ) { Icon(Icons.Filled.KeyboardArrowUp, contentDescription = t("Monter")) }
            androidx.compose.material3.IconButton(
                enabled = index < blocks.lastIndex,
                onClick = { onMoveBlock(block.kind, 1) },
                modifier = Modifier.testTag("home_block_down_${block.kind.id}"),
            ) { Icon(Icons.Filled.KeyboardArrowDown, contentDescription = t("Descendre")) }
            Switch(
                checked = block.enabled,
                onCheckedChange = { onSetBlockEnabled(block.kind, it) },
                modifier = Modifier.testTag("home_block_switch_${block.kind.id}"),
            )
        }
    }

    Spacer(Modifier.height(14.dp))
    Text(t("Collections"), style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold)
    val blocksContext = androidx.compose.ui.platform.LocalContext.current
    collections.take(visibleCollections).forEach { collection ->
        Column(Modifier.fillMaxWidth()) {
            // §tranche15-C : couverture mosaïque + bilan réel de la collection.
            dev.endlesssea.app.ui.surfaces.CollectionCoverMosaic(collection.items)
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(collection.name, style = MaterialTheme.typography.bodyLarge,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        dev.endlesssea.app.ui.surfaces.SurfacesLogic
                            .collectionStats(collection.items).summaryFr +
                            if (collection.rule.isLiving) {
                                " · " + t("vivante") + " · " + collection.rule.label()
                            } else {
                                ""
                            },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2, overflow = TextOverflow.Ellipsis,
                    )
                }
                Switch(
                    checked = collection.enabled,
                    onCheckedChange = { onSetCollectionEnabled(collection.id, it) },
                )
            }
            Row(
                Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                dev.endlesssea.app.ui.components.EsButton(
                    label = t("Dupliquer"),
                    onClick = { onDuplicateCollection(collection.id) },
                    role = dev.endlesssea.app.ui.components.EsButtonRole.Secondary,
                    enabled = collections.size < HomeCollections.MAX_COLLECTIONS,
                    disabledReason = if (collections.size >= HomeCollections.MAX_COLLECTIONS) {
                        t("Nombre maximal de collections atteint.")
                    } else null,
                )
                dev.endlesssea.app.ui.components.EsButton(
                    label = t("Partager la liste"),
                    onClick = {
                        val text = dev.endlesssea.app.ui.surfaces.SurfacesLogic
                            .exportCollectionText(collection.name, collection.items)
                        val intent = android.content.Intent(
                            android.content.Intent.ACTION_SEND,
                        ).apply {
                            type = "text/plain"
                            putExtra(android.content.Intent.EXTRA_SUBJECT, collection.name)
                            putExtra(android.content.Intent.EXTRA_TEXT, text)
                        }
                        runCatching {
                            blocksContext.startActivity(
                                android.content.Intent.createChooser(
                                    intent, t("Partager la collection"),
                                ),
                            )
                        }
                    },
                    role = dev.endlesssea.app.ui.components.EsButtonRole.Secondary,
                )
                dev.endlesssea.app.ui.components.EsButton(
                    label = t("Supprimer"),
                    onClick = { onDeleteCollection(collection.id) },
                    role = dev.endlesssea.app.ui.components.EsButtonRole.Danger,
                )
            }
        }
        Spacer(Modifier.height(10.dp))
    }
    if (visibleCollections < collections.size) {
        TextButton(
            onClick = {
                visibleCollections = (visibleCollections + 6)
                    .coerceAtMost(collections.size)
            },
            modifier = Modifier.fillMaxWidth()
                .testTag("home_collections_show_more"),
        ) {
            Text(t("Afficher la suite") +
                " (${collections.size - visibleCollections})")
        }
    }
    if (collections.size < HomeCollections.MAX_COLLECTIONS &&
        (favoritesCount > 0 || recentCount > 0)
    ) {
        OutlinedTextField(
            value = collectionName,
            onValueChange = { collectionName = it.take(80) },
            label = { Text(t("Nom de la collection")) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("home_collection_name"),
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (favoritesCount > 0) {
                TextButton(
                    enabled = collectionName.isNotBlank(),
                    onClick = {
                        onCreateCollection(collectionName, true)
                        collectionName = ""
                    },
                ) { Text(t("Depuis les favoris"), maxLines = 1) }
            }
            if (recentCount > 0) {
                TextButton(
                    enabled = collectionName.isNotBlank(),
                    onClick = {
                        onCreateCollection(collectionName, false)
                        collectionName = ""
                    },
                ) { Text(t("Depuis les récents"), maxLines = 1) }
            }
        }
    } else if (collections.isEmpty()) {
        Text(
            t("Ajoutez des favoris pour créer une collection."),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    // §restes-t2 : collection vivante — règle locale réévaluée sur la
    // bibliothèque (catégorie/genre/statut), valeurs réelles seulement.
    val ruleValues = availableRuleValues[ruleKind].orEmpty()
    var visibleRuleValues by remember(ruleKind, ruleValues.size) {
        mutableStateOf(minOf(10, ruleValues.size))
    }
    val orderedRuleValues = ruleValues.sortedByDescending { it == ruleValue }
    if (collections.size < HomeCollections.MAX_COLLECTIONS &&
        availableRuleValues.values.any { it.isNotEmpty() }
    ) {
        Text(
            t("Collection vivante : la rangée suit votre bibliothèque, sans instantané figé."),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (collectionName.isBlank()) {
            OutlinedTextField(
                value = collectionName,
                onValueChange = { collectionName = it.take(80) },
                label = { Text(t("Nom de la collection")) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
                    .testTag("home_living_collection_name"),
            )
        }
        Row(
            Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            listOf(
                "category" to "Catégorie",
                "genre" to "Genre",
                "status" to "Statut",
            ).forEach { (kind, label) ->
                FilterChip(
                    selected = ruleKind == kind,
                    onClick = { ruleKind = kind; ruleValue = "" },
                    modifier = Modifier.testTag("home_rule_kind_$kind"),
                    label = { Text(t(label), maxLines = 1, softWrap = false) },
                )
            }
        }
        if (ruleValues.isEmpty()) {
            Text(
                t("Aucune valeur de ce type dans votre bibliothèque pour le moment."),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            Row(
                Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                orderedRuleValues.take(visibleRuleValues).forEach { value ->
                    FilterChip(
                        selected = ruleValue == value,
                        onClick = { ruleValue = value },
                        modifier = Modifier.testTag("home_rule_value_$value"),
                        label = { Text(value, maxLines = 1, softWrap = false) },
                    )
                }
                if (visibleRuleValues < orderedRuleValues.size) {
                    TextButton(
                        onClick = {
                            visibleRuleValues = (visibleRuleValues + 10)
                                .coerceAtMost(orderedRuleValues.size)
                        },
                        modifier = Modifier.testTag("home_rule_values_show_more"),
                    ) {
                        Text(t("Afficher la suite") +
                            " (${orderedRuleValues.size - visibleRuleValues})")
                    }
                }
            }
            // §tranche15-C : aperçu expliqué avant création (collection
            // qui s'explique) — membres réels et raison d'entrée.
            if (ruleValue.isNotBlank()) {
                val previewRule = HomeCollectionRule.of(ruleKind, ruleValue)
                val preview = HomeCollections.evaluate(
                    HomeCollection(id = "", name = collectionName, items = emptyList(), rule = previewRule),
                    libraryPool,
                )
                Text(
                    t("Aperçu : ${preview.size} titre(s) entreraient dans cette collection."),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                )
                preview.take(5).forEach { item ->
                    val candidate = libraryPool.firstOrNull { it.item.id == item.id }
                    val reason = candidate?.let {
                        dev.endlesssea.app.ui.surfaces.SurfacesLogic.livingReason(
                            ruleKind, ruleValue, item, it.status, it.favorite,
                        )
                    }
                    Text(
                        "• ${item.title}" + (reason?.let { " — $it" } ?: ""),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Button(
                enabled = collectionName.isNotBlank() && ruleValue.isNotBlank(),
                onClick = {
                    onCreateLivingCollection(
                        collectionName,
                        HomeCollectionRule.of(ruleKind, ruleValue),
                    )
                    collectionName = ""
                    ruleValue = ""
                },
                modifier = Modifier.testTag("home_create_living_collection"),
            ) { Text(t("Créer la collection vivante"), maxLines = 1) }
        }
    }

    Spacer(Modifier.height(14.dp))
    Text(t("Recherches sauvegardées"), style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold)
    Text(
        t("Requête épinglée en rangée, actualisée au plus toutes les 6 heures."),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    savedSearches.forEach { search ->
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(search.query, style = MaterialTheme.typography.bodyLarge,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    listOf(
                        if (search.sourcePkg == "ALL") t("Toutes mes sources") else search.sourcePkg,
                        search.filterSummary(),
                    ).filter { it.isNotBlank() }.joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1,
                )
            }
            Switch(
                checked = search.enabled,
                onCheckedChange = { onSetSavedSearchEnabled(search.id, it) },
            )
            TextButton(onClick = { onDeleteSavedSearch(search.id) }) {
                Text(t("Supprimer"), maxLines = 1)
            }
        }
    }
    if (savedSearches.size < HomeSavedSearch.MAX_SAVED_SEARCHES) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it.take(120) },
                label = { Text(t("Requête à épingler")) },
                singleLine = true,
                modifier = Modifier.weight(1f).testTag("home_saved_search_query"),
            )
            Button(
                enabled = searchQuery.trim().length >= 2,
                onClick = {
                    onAddSavedSearch(searchQuery)
                    searchQuery = ""
                },
            ) { Text(t("Épingler"), maxLines = 1) }
        }
    }
    if (savedSearches.isNotEmpty()) {
        TextButton(onClick = onRefreshSavedSearches, modifier = Modifier.fillMaxWidth()) {
            Text(t("Actualiser les recherches épinglées"))
        }
    }
}
