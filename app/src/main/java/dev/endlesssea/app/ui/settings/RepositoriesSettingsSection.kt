package dev.endlesssea.app.ui.settings

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.endlesssea.app.i18n.t
import dev.endlesssea.app.ui.extensions.ExtensionsViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

internal fun sourcesSettingsPartForHighlight(tag: String?): String = when {
    tag == null -> "extensions"
    "repo" in tag -> "repos"
    "source_visible" in tag || "sources_show" in tag || "ext_config" in tag -> "visibility"
    "interleave" in tag || "ask_server" in tag || "auto_update" in tag || "nsfw" in tag -> "behavior"
    else -> "extensions"
}

@Composable
internal fun RepositoriesSettingsContent(
    viewModel: SettingsViewModel,
    state: SettingsUiState,
    onOpenExtensions: () -> Unit,
    onOpenTrackers: () -> Unit = {},
) {
    val context = LocalContext.current
    val autoUpdate by viewModel.autoUpdateExtensions.collectAsStateWithLifecycle()
    val showNsfw by viewModel.showNsfw.collectAsStateWithLifecycle()
    val hiddenSources by viewModel.hiddenSources.collectAsStateWithLifecycle()
    val hideNsfwCatalog by viewModel.hideNsfwCatalog.collectAsStateWithLifecycle()
    val askServer by viewModel.askServerBeforePlay.collectAsStateWithLifecycle()
    var addDialogOpen by remember { mutableStateOf(false) }
    var repoUrlDraft by remember { mutableStateOf("") }
    var deleteCandidate by remember { mutableStateOf<SettingsRepoUi?>(null) }
    var visibleRepositories by remember(state.repos.size) {
        mutableStateOf(minOf(8, state.repos.size))
    }
    var visibleInstalledSources by remember(state.installedSources.size) {
        mutableStateOf(minOf(10, state.installedSources.size))
    }
    var visibleExtensionSettings by remember(state.extWithSettings.size) {
        mutableStateOf(minOf(8, state.extWithSettings.size))
    }
    val highlightedSetting = LocalSettingsHighlight.current
    var sourcesPart by remember {
        mutableStateOf(sourcesSettingsPartForHighlight(highlightedSetting))
    }
    LaunchedEffect(highlightedSetting) {
        highlightedSetting?.let { sourcesPart = sourcesSettingsPartForHighlight(it) }
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            listOf(
                "extensions" to "Extensions",
                "repos" to "Dépôts",
                "behavior" to "Comportement",
                "visibility" to "Visibilité",
            ).forEach { (id, label) ->
                FilterChip(
                    selected = sourcesPart == id,
                    onClick = { sourcesPart = id },
                    label = { Text(t(label), maxLines = 1, softWrap = false) },
                    modifier = Modifier.testTag("sources_settings_part_$id"),
                )
            }
        }

        if (sourcesPart == "extensions") {
        SettingsSectionTitle("Vos extensions")
        SettingsGlassCard {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    t("Installer, activer et mettre à jour vos sources"),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    "${state.repos.size} dépôt(s) configuré(s) · ${state.extWithSettings.size} extension(s) active(s)",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Button(
                    onClick = onOpenExtensions,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settings_open_extensions_browser_btn"),
                ) {
                    Icon(Icons.Filled.Extension, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.size(8.dp))
                    Text(t("Ouvrir les extensions"))
                }
                OutlinedButton(
                    onClick = onOpenTrackers,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settings_open_trackers_btn"),
                ) {
                    Icon(Icons.Filled.Sync, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.size(8.dp))
                    Text(t("Comptes & suivi"))
                }
            }
        }
        }

        if (sourcesPart == "repos") {
        SettingsSectionTitle("Dépôts (${state.repos.size})")
        SettingsGlassCard {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedButton(
                    onClick = {
                        repoUrlDraft = ""
                        addDialogOpen = true
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("settings_add_repo_btn"),
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.size(6.dp))
                    Text(t("Ajouter un dépôt"), maxLines = 1, softWrap = false)
                }
                OutlinedButton(
                    onClick = viewModel::syncAllRepos,
                    enabled = !state.reposSyncing && state.repos.isNotEmpty(),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("settings_sync_all_repos_btn"),
                ) {
                    if (state.reposSyncing) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Filled.Sync, contentDescription = null, modifier = Modifier.size(18.dp))
                    }
                    Spacer(Modifier.size(6.dp))
                    Text(t("Tout synchroniser"), maxLines = 1, softWrap = false)
                }
            }

            if (state.repos.isEmpty()) {
                SettingsDivider()
                Column(
                    Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        t("Aucun dépôt : le catalogue est donc vide. Ajoutez l'adresse d'un dépôt de confiance, ou le catalogue Endless Sea."),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedButton(
                        onClick = viewModel::addDemoRepo,
                        enabled = !state.reposSyncing,
                        modifier = Modifier.testTag("settings_add_demo_repo_btn"),
                    ) {
                        Text(t("Ajouter le catalogue Endless Sea"))
                    }
                }
            } else {
                state.repos.take(visibleRepositories).forEach { repo ->
                    SettingsDivider()
                    RepoSourceRow(
                        repo = repo,
                        syncing = state.reposSyncing,
                        onToggle = { enabled -> viewModel.setRepoEnabled(repo.url, enabled) },
                        onSync = { viewModel.syncRepo(repo.url) },
                        onCopy = {
                            val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                            cb?.setPrimaryClip(ClipData.newPlainText("repo_url", repo.url))
                            Toast.makeText(context, "URL copiée", Toast.LENGTH_SHORT).show()
                        },
                        onDelete = { deleteCandidate = repo },
                    )
                }
                if (visibleRepositories < state.repos.size) {
                    SettingsDivider()
                    SettingsActionRow(
                        title = t("Afficher la suite") +
                            " (${state.repos.size - visibleRepositories})",
                        subtitle = t("Charger les dépôts suivants"),
                        tag = "settings_repositories_show_more",
                        onClick = {
                            visibleRepositories =
                                (visibleRepositories + 8).coerceAtMost(state.repos.size)
                        },
                    )
                }
            }
        }
        }

        if (sourcesPart == "behavior") {
        SettingsSectionTitle("Comportement des sources")
        SettingsGlassCard {
            SettingsSwitchRow(
                title = "Mises à jour automatiques des extensions",
                subtitle = "Met à jour les extensions installées lors de la synchronisation en Wi-Fi",
                checked = autoUpdate,
                tag = "settings_ext_auto_update_switch",
                onCheckedChange = viewModel::setAutoUpdateExtensions,
            )
            SettingsDivider()
            SettingsSwitchRow(
                title = "Afficher les sources 18+",
                subtitle = "Inclut les extensions marquées adultes dans le catalogue des dépôts",
                checked = showNsfw,
                tag = "settings_ext_nsfw_switch",
                onCheckedChange = viewModel::setShowNsfw,
            )
            SettingsDivider()
            // §recherche : ordre d'affichage des resultats multi-sources.
            SettingsSwitchRow(
                title = "Alterner les sources dans la recherche",
                subtitle = "Une fiche de chaque source à tour de rôle, au lieu de tout " +
                    "le lot de la première source puis le suivant",
                checked = dev.endlesssea.app.ui.search.SearchOrdering.Mode.of(state.searchResultOrder) ==
                    dev.endlesssea.app.ui.search.SearchOrdering.Mode.INTERLEAVED,
                tag = "settings_search_interleave",
                onCheckedChange = viewModel::setSearchInterleaved,
            )
            SettingsDivider()
            // §chantier-C : consommateur réel (fiche, choix du serveur)
            // enfin réglable ; désactivé = meilleur lien direct selon
            // vos priorités, sans fenêtre de choix.
            SettingsSwitchRow(
                title = "Demander le serveur avant de lire",
                subtitle = "Quand plusieurs serveurs existent et qu'aucun n'est confirmé pour ce titre, " +
                    "la fiche vous laisse choisir au lieu de partir sur le premier lien",
                checked = askServer,
                tag = "settings_ask_server_switch",
                onCheckedChange = viewModel::setAskServerBeforePlay,
            )
        }
        }

        if (sourcesPart == "visibility") {
        // §filtre-catalogue : choisir quelles extensions apparaissent.
        // Decoche = masquee du catalogue, mais toujours installee : ses
        // extracteurs continuent de servir les autres sources.
        if (state.installedSources.isNotEmpty()) {
            SettingsSectionTitle("Sources visibles dans le catalogue")
            SettingsGlassCard {
                SettingsSwitchRow(
                    title = "Masquer les sources 18+",
                    subtitle = "Les retire de l'accueil, d'Explorer et de la recherche. Elles restent installées.",
                    checked = hideNsfwCatalog,
                    tag = "settings_hide_nsfw_catalog",
                    onCheckedChange = viewModel::setHideNsfwCatalog,
                )
                SettingsDivider()
                state.installedSources.take(visibleInstalledSources)
                    .forEachIndexed { index, (pkg, name) ->
                    if (index > 0) SettingsDivider()
                    SettingsSwitchRow(
                        title = name,
                        subtitle = if (pkg in hiddenSources) "Masquée de l'accueil, d'Explorer et de la recherche" else "Visible",
                        checked = pkg !in hiddenSources,
                        tag = "settings_source_visible_$pkg",
                        onCheckedChange = { visible -> viewModel.setSourceHidden(pkg, !visible) },
                    )
                }
                if (visibleInstalledSources < state.installedSources.size) {
                    SettingsDivider()
                    SettingsActionRow(
                        title = t("Afficher la suite") +
                            " (${state.installedSources.size - visibleInstalledSources})",
                        subtitle = t("Charger les sources suivantes"),
                        tag = "settings_visible_sources_show_more",
                        onClick = {
                            visibleInstalledSources =
                                (visibleInstalledSources + 10)
                                    .coerceAtMost(state.installedSources.size)
                        },
                    )
                }
                if (hiddenSources.isNotEmpty()) {
                    SettingsDivider()
                    SettingsActionRow(
                        title = "Tout réafficher",
                        subtitle = "${hiddenSources.size} source(s) masquée(s)",
                        tag = "settings_sources_show_all",
                        onClick = viewModel::showAllSources,
                    )
                }
            }
        }

        if (state.extWithSettings.isNotEmpty()) {
            SettingsSectionTitle("Réglages propres aux extensions")
            SettingsGlassCard {
                state.extWithSettings.take(visibleExtensionSettings)
                    .forEachIndexed { index, (pkg, name) ->
                    if (index > 0) SettingsDivider()
                    SettingsActionRow(
                        title = name,
                        subtitle = pkg,
                        tag = "settings_ext_config_$pkg",
                        onClick = { viewModel.openExtSettings(pkg, name) },
                    )
                }
                if (visibleExtensionSettings < state.extWithSettings.size) {
                    SettingsDivider()
                    SettingsActionRow(
                        title = t("Afficher la suite") +
                            " (${state.extWithSettings.size - visibleExtensionSettings})",
                        subtitle = t("Charger les réglages d'extensions suivants"),
                        tag = "settings_extension_configs_show_more",
                        onClick = {
                            visibleExtensionSettings =
                                (visibleExtensionSettings + 8)
                                    .coerceAtMost(state.extWithSettings.size)
                        },
                    )
                }
            }
        }
        }
        Spacer(Modifier.height(12.dp))
    }

    if (addDialogOpen) {
        AlertDialog(
            onDismissRequest = { addDialogOpen = false },
            title = { Text(t("Ajouter un dépôt d'extensions")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        t("Collez l'adresse d'un dépôt (index JSON ou GitHub). Un dépôt fournit du code qui s'exécutera dans l'application : n'ajoutez que des dépôts en qui vous avez confiance."),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedTextField(
                        value = repoUrlDraft,
                        onValueChange = { repoUrlDraft = it },
                        singleLine = true,
                        label = { Text(t("URL du dépôt (https://…)")) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_repo_url_input"),
                    )
                    FilterChip(
                        selected = repoUrlDraft.trim() == ExtensionsViewModel.DEMO_REPO_URL,
                        onClick = { repoUrlDraft = ExtensionsViewModel.DEMO_REPO_URL },
                        label = { Text(t("Catalogue Endless Sea (démo)"), maxLines = 1, softWrap = false) },
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val url = repoUrlDraft.trim()
                        addDialogOpen = false
                        viewModel.addRepo(url)
                    },
                    enabled = repoUrlDraft.trim().startsWith("http", ignoreCase = true),
                    modifier = Modifier.testTag("settings_repo_add_confirm"),
                ) {
                    Text(t("Ajouter"))
                }
            },
            dismissButton = {
                TextButton(onClick = { addDialogOpen = false }) { Text(t("Annuler")) }
            },
        )
    }

    deleteCandidate?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteCandidate = null },
            title = { Text(t("Retirer ce dépôt ?")) },
            text = { Text("${target.name}\n${target.url}\n\n" + t("Ses extensions disparaîtront du catalogue. Celles déjà installées restent installées.")) },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.removeRepo(target.url)
                        deleteCandidate = null
                    },
                    modifier = Modifier.testTag("settings_repo_delete_confirm"),
                ) {
                    Text(t("Supprimer"))
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteCandidate = null }) { Text(t("Annuler")) }
            },
        )
    }
}

@Composable
private fun RepoSourceRow(
    repo: SettingsRepoUi,
    syncing: Boolean,
    onToggle: (Boolean) -> Unit,
    onSync: () -> Unit,
    onCopy: () -> Unit,
    onDelete: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .testTag("settings_repo_row_${repo.name}"),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        repo.name.ifBlank { repo.url },
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (repo.extensionCount > 0) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                        ) {
                            Text(
                                "${repo.extensionCount} ext.",
                                style = MaterialTheme.typography.labelSmall,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            )
                        }
                    }
                }
                Text(
                    repo.url,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Switch(
                checked = repo.enabled,
                onCheckedChange = onToggle,
                modifier = Modifier.testTag("settings_repo_switch_${repo.name}"),
            )
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            val syncLabel = if (repo.lastSyncAt > 0L) {
                "Synchro : ${formatSyncTime(repo.lastSyncAt)}"
            } else {
                t("Jamais synchronisé")
            }
            Text(
                repo.error?.let { "Erreur : $it" } ?: syncLabel,
                style = MaterialTheme.typography.labelSmall,
                color = if (repo.error != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            IconButton(
                onClick = onSync,
                enabled = !syncing,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("settings_repo_sync_${repo.name}"),
            ) {
                Icon(Icons.Filled.Refresh, contentDescription = t("Synchroniser ce dépôt"))
            }
            IconButton(
                onClick = onCopy,
                modifier = Modifier.size(48.dp),
            ) {
                Icon(Icons.Filled.ContentCopy, contentDescription = t("Copier l'URL du dépôt"))
            }
            IconButton(
                onClick = onDelete,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("settings_repo_delete_${repo.name}"),
            ) {
                Icon(
                    Icons.Filled.Delete,
                    contentDescription = t("Supprimer ce dépôt"),
                    tint = MaterialTheme.colorScheme.error,
                )
            }
        }
    }
}

private fun formatSyncTime(epochMs: Long): String =
    runCatching { SimpleDateFormat("dd/MM HH:mm", Locale.FRANCE).format(Date(epochMs)) }
        .getOrDefault("--/--")
