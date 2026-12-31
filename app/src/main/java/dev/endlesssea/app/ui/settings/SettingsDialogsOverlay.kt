@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
package dev.endlesssea.app.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import dev.endlesssea.app.i18n.t
import dev.endlesssea.app.ui.player.CustomSkipDialog
import dev.endlesssea.app.ui.components.glass
import dev.endlesssea.app.update.UpdateProgressDialog

@Composable
internal fun SettingsDialogsOverlay(
    viewModel: SettingsViewModel,
    state: SettingsUiState,
    showNumbersDialog: Boolean,
    onDismissNumbers: () -> Unit,
    showSpeedDialog: Boolean,
    onDismissSpeed: () -> Unit,
    showGenreManager: Boolean,
    onDismissGenres: () -> Unit,
    showSkipDialog: Boolean,
    onDismissSkip: () -> Unit,
    confirmReset: Boolean,
    onDismissReset: () -> Unit,
    confirmCache: Boolean,
    onDismissCache: () -> Unit,
    confirmParts: Boolean,
    onDismissParts: () -> Unit,
    editLock: Boolean,
    lockDraft: String,
    onLockDraftChange: (String) -> Unit,
    onDismissLock: () -> Unit,
) {
    val context = LocalContext.current

    if (editLock) {
        AlertDialog(
            onDismissRequest = onDismissLock,
            title = { Text(t("Code de l'application")) },
            text = {
                Column {
                    Text(t("Laisse vide pour retirer le code. Quatre caractères minimum."), style = MaterialTheme.typography.bodySmall)
                    OutlinedTextField(
                        value = lockDraft,
                        onValueChange = { onLockDraftChange(it.take(64)) },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = lockDraft.isBlank() || lockDraft.trim().length >= 4,
                    onClick = { viewModel.setAppLockCode(lockDraft); onDismissLock() },
                ) { Text(if (lockDraft.isBlank()) t("Retirer le code") else t("Enregistrer")) }
            },
            dismissButton = { TextButton(onClick = onDismissLock) { Text(t("Annuler")) } },
        )
    }

    if (confirmReset) {
        AlertDialog(
            onDismissRequest = onDismissReset,
            title = { Text(t("Revenir aux paramètres par défaut ?")) },
            text = { Text(t("Tous les réglages d'affichage, de lecture et de téléchargement reviendront à l'origine. Les comptes, jetons, bibliothèque et vidéos restent.")) },
            confirmButton = { TextButton(onClick = { onDismissReset(); viewModel.resetAllSettings() }) { Text(t("Réinitialiser")) } },
            dismissButton = { TextButton(onClick = onDismissReset) { Text(t("Annuler")) } },
        )
    }

    if (confirmCache) {
        AlertDialog(
            onDismissRequest = onDismissCache,
            title = { Text(t("Vider les caches ?")) },
            text = { Text(t("Les images et fichiers temporaires seront supprimés. Les vidéos téléchargées restent.")) },
            confirmButton = { TextButton(onClick = { onDismissCache(); viewModel.clearAllCaches() }) { Text(t("Vider")) } },
            dismissButton = { TextButton(onClick = onDismissCache) { Text(t("Annuler")) } },
        )
    }

    if (confirmParts) {
        AlertDialog(
            onDismissRequest = onDismissParts,
            title = { Text(t("Supprimer les fichiers incomplets ?")) },
            text = { Text(t("Les téléchargements terminés ne sont pas supprimés.")) },
            confirmButton = { TextButton(onClick = { onDismissParts(); viewModel.clearIncompleteDownloads() }) { Text(t("Supprimer")) } },
            dismissButton = { TextButton(onClick = onDismissParts) { Text(t("Annuler")) } },
        )
    }

    UpdateProgressDialog(
        onRetry = state.lastFailedUpdate?.let { info -> { viewModel.retryUpdateDownload(context, info) } },
    )

    if (showNumbersDialog) {
        AlertDialog(
            onDismissRequest = onDismissNumbers,
            confirmButton = { TextButton(onClick = onDismissNumbers) { Text(t("Fermer")) } },
            title = { Text(t("Connexions")) },
            text = {
                Column(
                    Modifier
                        .heightIn(max = dev.endlesssea.app.ui.components.dialogContentMaxHeight(520.dp))
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(t("Segments par fichier"), style = MaterialTheme.typography.labelLarge)
                    // §telechargements : c'est ICI que vivent les « 64 » d'AniZen
                    // (MAX_CONNS_PER_EPISODE = 64), et non dans le nombre de fichiers.
                    androidx.compose.foundation.layout.FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        listOf(1, 2, 4, 8, 16, 32, 64).forEach { n ->
                            FilterChip(selected = state.partsPerTask == n, onClick = { viewModel.setPartsPerTask(n) }, label = { Text("$n", maxLines = 1, softWrap = false) })
                        }
                    }
                    Text(t("Tâches simultanées"), style = MaterialTheme.typography.labelLarge)
                    // §telechargements : jusqu'a 64 taches simultanees. Les paliers
                    // hauts restent soumis aux garde-fous memoire du moteur.
                    androidx.compose.foundation.layout.FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        listOf(1, 2, 4, 8, 16, 32, 64).forEach { n ->
                            FilterChip(selected = state.parallelTasks == n, onClick = { viewModel.setParallelTasks(n) }, label = { Text("$n", maxLines = 1, softWrap = false) })
                        }
                    }
                    // §telechargements : montrer CE QUI S'APPLIQUE.
                    // Choisir « 64 taches » et « 64 segments » donnait
                    // silencieusement 2 segments par fichier, parce que le
                    // produit taches x segments est plafonne. L'utilisateur
                    // voyait 64 coche et obtenait 2, sans la moindre
                    // indication. On affiche donc le resultat du calcul.
                    val applied = dev.endlesssea.downloader.effectiveDownloadParallelism(
                        requestedTasks = state.parallelTasks,
                        requestedParts = state.partsPerTask,
                        dataSaver = false,
                        // 0 = memoire inconnue : le calcul respecte alors le
                        // choix de l'utilisateur et n'applique que le plafond
                        // structurel. C'est exactement ce qu'on veut montrer
                        // ici ; la reduction liee a la memoire est signalee
                        // par la phrase en dessous.
                        availableMemoryBytes = 0L,
                        requestedPerSource = state.tasksPerSource,
                    )
                    Text(
                        t("Appliqué : ${applied.tasks} tâche(s) × ${applied.parts} segment(s) = ${applied.tasks * applied.parts} connexions"),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    if (applied.parts < state.partsPerTask || applied.tasks < state.parallelTasks) {
                        Text(
                            t("Le total est plafonné à ${dev.endlesssea.downloader.MAX_TOTAL_CONNECTIONS} connexions : plus de tâches signifie moins de segments par fichier."),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Text(
                        t("Sur un appareil à court de mémoire, le moteur descend encore en dessous au moment du téléchargement."),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(t("Tâches par source"), style = MaterialTheme.typography.labelLarge)
                    Text(
                        t("Au-delà, un même site répond souvent par une erreur."),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    androidx.compose.foundation.layout.FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        listOf(1, 2, 3, 4, 8, 16).forEach { n ->
                            FilterChip(selected = state.tasksPerSource == n, onClick = { viewModel.setTasksPerSource(n) }, label = { Text("$n", maxLines = 1, softWrap = false) })
                        }
                    }
                }
            },
        )
    }

    state.editingExt?.let { editing ->
        ExtensionSettingsDialog(editing = editing, onSave = viewModel::saveExtSetting, onDismiss = viewModel::closeExtSettings)
    }

    state.availableUpdate?.let { update ->
        AlertDialog(
            onDismissRequest = { viewModel.dismissUpdate() },
            modifier = Modifier.glass(cornerRadius = 28.dp),
            containerColor = androidx.compose.ui.graphics.Color.Transparent,
            confirmButton = { Button(onClick = { viewModel.startUpdate(context) }) { Text(t("Télécharger ici")) } },
            dismissButton = { TextButton(onClick = { viewModel.dismissUpdate() }) { Text(t("Plus tard")) } },
            title = { Text("Mise à jour ${update.tag}") },
            text = {
                Column(
                    Modifier.heightIn(max = dev.endlesssea.app.ui.components.dialogContentMaxHeight(420.dp)).verticalScroll(rememberScrollState()),
                ) {
                    Text(
                        update.notes.ifBlank { "Nouvelle version disponible sur GitHub Releases." },
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            },
        )
    }

    if (showSpeedDialog) {
        AlertDialog(
            onDismissRequest = onDismissSpeed,
            confirmButton = { TextButton(onClick = onDismissSpeed) { Text(t("Fermer")) } },
            title = { Text(t("Vitesse de lecture par défaut")) },
            text = {
                androidx.compose.foundation.layout.FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f).forEach { s ->
                        FilterChip(selected = state.defaultSpeed == s, onClick = { viewModel.setDefaultSpeed(s) }, label = { Text("${s}×", maxLines = 1, softWrap = false) })
                    }
                }
            },
        )
    }

    if (showGenreManager) GenreManagerDialog(state.genres, viewModel, onDismissGenres)

    if (showSkipDialog) {
        val buttons by viewModel.skipButtons.collectAsState(initial = emptyList())
        CustomSkipDialog(
            buttons = buttons,
            onAdd = { label, seconds -> viewModel.addSkipButton(label, seconds) },
            onUpdate = { viewModel.updateSkipButton(it) },
            onDelete = { viewModel.deleteSkipButton(it) },
            onDismiss = onDismissSkip,
        )
    }
}
