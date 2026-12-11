@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package dev.endlesssea.app.ui.extensions

import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.endlesssea.app.SafeAsyncImage
import dev.endlesssea.app.i18n.t
import dev.endlesssea.app.ui.components.GlassCard
import dev.endlesssea.extensions.api.model.ExtensionSetting

@Composable
internal fun ShelfCard(
    title: String,
    count: Int,
    selected: Boolean,
    onClick: () -> Unit,
    iconUrl: String? = null,
    badge: Int = 0,
    dimmed: Boolean = false,
    hasError: Boolean = false,
    tag: String? = null,
) {
    val shape = RoundedCornerShape(18.dp)
    GlassCard(
        modifier = Modifier
            .width(142.dp)
            .then(if (tag != null) Modifier.testTag(tag) else Modifier)
            .then(
                if (selected) Modifier.border(1.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.72f), shape)
                else Modifier,
            )
            .clickable(onClick = onClick),
        cornerRadius = 18.dp,
        contentPadding = PaddingValues(12.dp),
    ) {
        Column(Modifier.fillMaxWidth()) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                SafeAsyncImage(
                    url = iconUrl,
                    contentDescription = title,
                    modifier = Modifier.size(36.dp).clip(RoundedCornerShape(10.dp)),
                )
                Spacer(Modifier.weight(1f))
                when {
                    badge > 0 -> Surface(
                        color = MaterialTheme.colorScheme.primary,
                        shape = RoundedCornerShape(8.dp),
                    ) {
                        Text(
                            "$badge",
                            color = MaterialTheme.colorScheme.onPrimary,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }
                    hasError -> Icon(
                        Icons.Filled.Warning,
                        contentDescription = t("Erreur"),
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(16.dp),
                    )
                    selected -> Icon(
                        Icons.Filled.Check,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            Text(
                title,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.labelLarge,
                color = if (dimmed) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
            )
            Text(
                "$count",
                style = MaterialTheme.typography.titleMedium,
                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Box(
                Modifier
                    .padding(top = 6.dp)
                    .fillMaxWidth()
                    .height(2.5.dp)
                    .clip(shape)
                    .background(if (selected) MaterialTheme.colorScheme.primary else Color.Transparent),
            )
        }
    }
}

@Composable
internal fun UpdateHubBanner(
    updatesCount: Int,
    batchProgress: Pair<Int, Int>?,
    onUpdateAll: () -> Unit,
) {
    GlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .testTag("update_all_extensions_banner")
            .clickable(enabled = batchProgress == null, onClick = onUpdateAll),
        cornerRadius = 16.dp,
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (batchProgress != null) {
                CircularProgressIndicator(
                    modifier = Modifier.size(20.dp),
                    strokeWidth = 2.5.dp,
                    color = MaterialTheme.colorScheme.primary,
                )
            } else {
                Icon(Icons.Filled.Download, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    if (batchProgress != null) {
                        t("Mise à jour en cours") + " (${batchProgress.first}/${batchProgress.second})"
                    } else {
                        t("Tout mettre à jour")
                    },
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                )
                Text(
                    "$updatesCount " + t("extension(s) avec nouvelle version disponible"),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer,
                shape = CircleShape,
            ) {
                Text(
                    "$updatesCount",
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                )
            }
        }
    }
}

@Composable
internal fun StoreRow(
    name: String,
    line: String,
    meta: String,
    iconUrl: String?,
    onClick: () -> Unit,
    trailing: @Composable () -> Unit,
    error: String? = null,
    badge: String? = null,
    formatTag: String? = null,
    tag: String? = null,
) {
    GlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (tag != null) Modifier.testTag(tag) else Modifier)
            .clickable(onClick = onClick),
        cornerRadius = 16.dp,
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            SafeAsyncImage(
                url = iconUrl,
                contentDescription = name,
                modifier = Modifier.size(48.dp).clip(RoundedCornerShape(14.dp)),
            )
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        name,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (!formatTag.isNullOrBlank()) {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainerHighest,
                            shape = RoundedCornerShape(6.dp),
                        ) {
                            Text(
                                formatTag,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
                            )
                        }
                    }
                    if (!badge.isNullOrBlank()) {
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer,
                            shape = RoundedCornerShape(6.dp),
                        ) {
                            Text(
                                badge,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            )
                        }
                    }
                }
                if (line.isNotBlank()) {
                    Text(
                        line,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (meta.isNotBlank()) {
                    Text(
                        meta,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (!error.isNullOrBlank()) {
                    Text(
                        error,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            trailing()
        }
    }
}

@Composable
internal fun StoreChip(label: String, selected: Boolean, onClick: () -> Unit) {
    Surface(
        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onClick),
    ) {
        Text(
            label,
            maxLines = 1,
            style = MaterialTheme.typography.labelLarge,
            color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
        )
    }
}

@Composable
internal fun EmptyStore(onAdd: () -> Unit) {
    GlassCard(contentPadding = PaddingValues(16.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                t("Collez l'adresse d'un dépôt d'extensions ou installez un fichier local (.js / .esx / .json)."),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Button(
                onClick = onAdd,
                modifier = Modifier.testTag("empty_add_repo_button"),
            ) { Text(t("Ajouter un dépôt")) }
        }
    }
}

@Composable
internal fun AddRepoDialog(
    hasDemoRepo: Boolean,
    onAdd: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    var repoUrl by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(t("Ajouter un dépôt")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = repoUrl,
                    onValueChange = { repoUrl = it },
                    placeholder = { Text(t("index.json, URL GitHub, ou .js / .esx")) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("repo_url_input"),
                    trailingIcon = {
                        IconButton(
                            onClick = {
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                val pasted = cm?.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString()?.trim()
                                if (!pasted.isNullOrBlank()) repoUrl = pasted
                            },
                            modifier = Modifier.testTag("paste_repo_url_button"),
                        ) {
                            Icon(Icons.Filled.ContentPaste, contentDescription = t("Coller"))
                        }
                    },
                )
                Text(
                    t("Collez un lien index.json, un dépôt GitHub ou un script .js / paquet .esx direct."),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (!hasDemoRepo) {
                    OutlinedButton(
                        onClick = {
                            onAdd(ExtensionsViewModel.DEMO_REPO_URL)
                            onDismiss()
                        },
                        modifier = Modifier.fillMaxWidth().testTag("add_demo_repo_button"),
                    ) {
                        Text(t("Ajouter le catalogue de démonstration"))
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onAdd(repoUrl)
                    onDismiss()
                },
                enabled = repoUrl.isNotBlank(),
                modifier = Modifier.testTag("confirm_add_repo_button"),
            ) { Text(t("Ajouter")) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(t("Annuler")) } },
    )
}

@Composable
internal fun ExtensionSettingsDialog(
    editing: dev.endlesssea.app.ui.settings.ExtSettingsUi,
    viewModel: ExtensionsViewModel,
) {
    // Refonte. L'ancienne version avait trois defauts concrets :
    //  - aucun defilement : au-dela de quelques reglages, les derniers
    //    etaient hors de l'ecran et inatteignables ;
    //  - les choix d'une liste etaient poses dans une Row sans defilement,
    //    donc les options nombreuses sortaient de l'ecran ;
    //  - chaque champ de texte exigeait son propre « Enregistrer », et
    //    fermer la boite perdait les saisies sans prevenir.
    val scroll = rememberScrollState()
    var dirty by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    val hasPending = dirty.any { (key, value) ->
        editing.entries.firstOrNull { it.key == key }?.value != value
    }

    fun commitAll() {
        dirty.forEach { (key, value) ->
            if (editing.entries.firstOrNull { it.key == key }?.value != value) {
                viewModel.saveExtSetting(editing.pkg, key, value)
            }
        }
        dirty = emptyMap()
    }

    AlertDialog(
        onDismissRequest = { viewModel.closeExtSettings() },
        modifier = Modifier.testTag("ext_settings_dialog"),
        confirmButton = {
            TextButton(
                onClick = { commitAll(); viewModel.closeExtSettings() },
                modifier = Modifier.testTag("ext_settings_save"),
            ) { Text(if (hasPending) t("Enregistrer et fermer") else t("Fermer")) }
        },
        dismissButton = if (hasPending) {
            { TextButton(onClick = { viewModel.closeExtSettings() }) { Text(t("Abandonner")) } }
        } else {
            null
        },
        title = {
            Column {
                Text(editing.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    t("Réglages de l'extension"),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        text = {
            if (editing.entries.isEmpty()) {
                Text(
                    t("Cette extension ne propose aucun réglage."),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                return@AlertDialog
            }
            Column(
                Modifier
                    .heightIn(max = 460.dp)
                    .verticalScroll(scroll),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                editing.entries.forEach { entry ->
                    val current = dirty[entry.key] ?: entry.value
                    when {
                        entry.type == ExtensionSetting.Type.SWITCH -> {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(t(entry.title), style = MaterialTheme.typography.bodyLarge)
                                    entry.summary?.let {
                                        Text(
                                            it,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                                Switch(
                                    checked = current == "true",
                                    onCheckedChange = {
                                        viewModel.saveExtSetting(editing.pkg, entry.key, it.toString())
                                    },
                                )
                            }
                        }

                        entry.type == ExtensionSetting.Type.LIST && entry.options.isNotEmpty() -> {
                            Column(Modifier.fillMaxWidth()) {
                                Text(t(entry.title), style = MaterialTheme.typography.bodyLarge)
                                entry.summary?.let {
                                    Text(
                                        it,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Spacer(Modifier.height(6.dp))
                                // Les options passent a la ligne au lieu de
                                // sortir de l'ecran.
                                androidx.compose.foundation.layout.FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    entry.options.forEach { opt ->
                                        StoreChip(opt, current == opt) {
                                            viewModel.saveExtSetting(editing.pkg, entry.key, opt)
                                        }
                                    }
                                }
                            }
                        }

                        else -> {
                            OutlinedTextField(
                                value = current,
                                onValueChange = { dirty = dirty + (entry.key to it) },
                                label = { Text(t(entry.title), maxLines = 1, softWrap = false) },
                                supportingText = entry.summary?.let { { Text(it) } },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                                visualTransformation = if (entry.type == ExtensionSetting.Type.PASSWORD) {
                                    PasswordVisualTransformation()
                                } else {
                                    VisualTransformation.None
                                },
                            )
                        }
                    }
                }
            }
        },
    )
}

@Composable
internal fun ExtensionDetailDialog(
    title: String,
    version: String,
    origin: String,
    description: String,
    permissions: List<String>,
    sourceUrl: String?,
    formatTag: String? = null,
    sizeLabel: String? = null,
    primaryActionLabel: String? = null,
    onPrimaryAction: (() -> Unit)? = null,
    secondaryActionLabel: String? = null,
    onSecondaryAction: (() -> Unit)? = null,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val github = dev.endlesssea.app.extensions.ExtensionOrigin.githubPage(sourceUrl)
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (secondaryActionLabel != null && onSecondaryAction != null) {
                    TextButton(onClick = { onSecondaryAction(); onDismiss() }) {
                        Text(t(secondaryActionLabel), color = MaterialTheme.colorScheme.error)
                    }
                }
                if (primaryActionLabel != null && onPrimaryAction != null) {
                    Button(
                        onClick = { onPrimaryAction(); onDismiss() },
                        modifier = Modifier.testTag("ext_detail_primary_action"),
                    ) {
                        Text(t(primaryActionLabel))
                    }
                } else if (github != null) {
                    TextButton(onClick = {
                        runCatching {
                            context.startActivity(
                                Intent(Intent.ACTION_VIEW, Uri.parse(github))
                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                            )
                        }
                    }) { Text(t("Voir la source")) }
                } else {
                    TextButton(onClick = onDismiss) { Text(t("Fermer")) }
                }
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (primaryActionLabel != null && onPrimaryAction != null && github != null) {
                    TextButton(onClick = {
                        runCatching {
                            context.startActivity(
                                Intent(Intent.ACTION_VIEW, Uri.parse(github))
                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                            )
                        }
                    }) { Text(t("Source")) }
                }
                if ((primaryActionLabel != null && onPrimaryAction != null) || github != null) {
                    TextButton(onClick = onDismiss) { Text(t("Fermer")) }
                }
            }
        },
        title = { Text(t(title), maxLines = 2, overflow = TextOverflow.Ellipsis) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val versionLine = listOfNotNull(
                    "v$version",
                    formatTag,
                    sizeLabel,
                ).joinToString(" · ")
                Text(versionLine, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
                if (origin.isNotBlank()) Text(origin, style = MaterialTheme.typography.bodyMedium)
                if (description.isNotBlank()) Text(description, style = MaterialTheme.typography.bodySmall)
                Text(
                    t("Permissions") + " : " + permissions.ifEmpty { listOf(t("aucune")) }.joinToString(),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
    )
}

@Composable
internal fun ExtensionAnalyticsDialog(
    summary: dev.endlesssea.core.analytics.ExtensionAnalyticsSummary,
    onToggleOptIn: (Boolean) -> Unit,
    onCopyJson: () -> Unit,
    onPurge: () -> Unit,
    onDismiss: () -> Unit,
) {
    val hasData = summary.totalAttempts > 0 || summary.usageStats.totalUsageCalls > 0
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(t("Statistiques des extensions")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(t("Diagnostics anonymisés (Opt-In)"), style = MaterialTheme.typography.bodyLarge)
                        Text(
                            t("Désactivé par défaut · aucune URL, requête, titre, AdID ni donnée personnelle collectée."),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = summary.optInEnabled,
                        onCheckedChange = onToggleOptIn,
                        modifier = Modifier.testTag("ext_analytics_opt_in_switch"),
                    )
                }
                if (!summary.optInEnabled && !hasData) {
                    Text(
                        t("Activez cette option pour mesurer le taux de succès, la latence des extensions et les pannes réseau ou de signature."),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else if (!hasData) {
                    Text(
                        t("Collecte active. Aucune statistique enregistrée depuis l'activation."),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    if (summary.totalAttempts > 0) {
                        val rate = String.format(java.util.Locale.US, "%.1f %%", summary.successRatePercent)
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    "Installations — réussite : $rate",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                                Text(
                                    "${summary.successCount} succès · ${summary.failureCount} échec(s) · moy. ${summary.averageDurationMs} ms",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                    val u = summary.usageStats
                    if (u.totalUsageCalls > 0) {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    "Usage runtime : ${u.totalUsageCalls} appels",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                                Text(
                                    "Recherche ${u.searchCalls} · Catalogue ${u.catalogCalls} · Extraction ${u.extractionCalls} · Moy. ${u.averageUsageDurationMs} ms",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                u.topUsedExtensions.take(3).forEach { extStat ->
                                    val okRate = String.format(java.util.Locale.US, "%.0f %%", extStat.successRatePercent)
                                    Text(
                                        "${extStat.extensionKey} : ${extStat.calls} appel(s), $okRate",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                    if (summary.perSource.isNotEmpty()) {
                        Text(t("Par origine"), style = MaterialTheme.typography.labelLarge)
                        summary.perSource.forEach { (src, stats) ->
                            val srcRate = String.format(java.util.Locale.US, "%.0f %%", stats.successRatePercent)
                            Text(
                                "${src.label} : ${stats.successes}/${stats.attempts} ($srcRate)",
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                    if (summary.errorCounts.isNotEmpty()) {
                        Text(t("Erreurs catégorisées"), style = MaterialTheme.typography.labelLarge)
                        summary.errorCounts.entries.take(4).forEach { (cat, count) ->
                            Text(
                                "• ${cat.label} ($count) — ${cat.advice}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                            )
                        }
                    }
                    if (summary.topFailingExtensions.isNotEmpty()) {
                        Text(t("Extensions instables"), style = MaterialTheme.typography.labelLarge)
                        summary.topFailingExtensions.take(3).forEach { item ->
                            Text(
                                "${item.extensionKey} : ${item.failures} échec(s) (${item.lastErrorCategory.label})",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (hasData) {
                    TextButton(onClick = onCopyJson, modifier = Modifier.testTag("ext_analytics_copy_button")) {
                        Text(t("Copier JSON"))
                    }
                    TextButton(onClick = onPurge, modifier = Modifier.testTag("ext_analytics_purge_button")) {
                        Text(t("Purger"), color = MaterialTheme.colorScheme.error)
                    }
                }
                    TextButton(onClick = onDismiss) { Text(t("Fermer")) }
                }
            },
    )
}

@Composable
internal fun SharedExtractorsDialog(
    extractors: List<dev.endlesssea.extensions.loader.SharedExtractorRegistry.ContributedExtractorInfo>,
    testResult: String?,
    onTestUrl: (String) -> Unit,
    onSharePack: (() -> Unit)? = null,
    onShareResult: ((String) -> Unit)? = null,
    onDismiss: () -> Unit,
) {
    var testUrl by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(t("Extracteurs transmis à l'app")) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 440.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    t("Les extensions activées partagent ces extracteurs avec le téléchargeur, les extras et les autres sources."),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedTextField(
                        value = testUrl,
                        onValueChange = { testUrl = it },
                        placeholder = { Text(t("Tester une URL embed…")) },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("shared_extractor_test_input"),
                    )
                    Button(
                        onClick = { onTestUrl(testUrl) },
                        enabled = testUrl.isNotBlank(),
                        modifier = Modifier.testTag("shared_extractor_test_button"),
                    ) {
                        Text(t("Tester"))
                    }
                }
                if (!testResult.isNullOrBlank()) {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                testResult,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            if (onShareResult != null && testResult.contains("->")) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.End,
                                ) {
                                    TextButton(
                                        onClick = { onShareResult(testResult) },
                                        modifier = Modifier.testTag("shared_extractor_share_result"),
                                    ) {
                                        Text(t("Partager les flux"))
                                    }
                                }
                            }
                        }
                    }
                }
                if (extractors.isEmpty()) {
                    Text(
                        t("Aucun extracteur dédié fourni par les extensions actives (le sniffer universel reste actif)."),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    extractors.forEach { info ->
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        info.extractorName,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Surface(
                                        color = MaterialTheme.colorScheme.secondaryContainer,
                                        shape = RoundedCornerShape(8.dp),
                                    ) {
                                        Text(
                                            "${info.extensionName} · P${info.priority}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                        )
                                    }
                                }
                                if (info.mainUrl.isNotBlank()) {
                                    Text(
                                        info.mainUrl,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                if (info.hosts.isNotEmpty()) {
                                    Text(
                                        info.hosts.joinToString(" · "),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        dismissButton = if (onSharePack != null && extractors.isNotEmpty()) {
            {
                TextButton(
                    onClick = onSharePack,
                    modifier = Modifier.testTag("shared_extractor_share_pack"),
                ) {
                    Text(t("Partager le pack (.js)"))
                }
            }
        } else null,
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(t("Fermer")) }
        },
    )
}
