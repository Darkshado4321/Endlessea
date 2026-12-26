@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package dev.endlesssea.app.ui.extensions

import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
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
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.endlesssea.app.SafeAsyncImage
import dev.endlesssea.app.i18n.t
import dev.endlesssea.app.ui.components.EsEmptyBlock
import dev.endlesssea.app.ui.components.EsTonalCard
import dev.endlesssea.extensions.api.model.ExtensionSetting

/**
 * Composants de l'écran Extensions (chantier I). L'ancienne « étagère » de
 * cartes-dépôts (ShelfCard) est supprimée : elle mélangeait vues et dépôts
 * dans une rangée horizontale difficile à lire au D-pad. Les vues sont
 * désormais trois onglets nommés (Installées / Catalogue / Dépôts).
 */

@Composable
internal fun UpdateHubBanner(
    updatesCount: Int,
    batchProgress: Pair<Int, Int>?,
    onUpdateAll: () -> Unit,
    dense: Boolean = false,
) {
    EsTonalCard(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .border(
                1.dp,
                MaterialTheme.colorScheme.primary.copy(alpha = 0.45f),
                RoundedCornerShape(18.dp),
            )
            .testTag("update_all_extensions_banner")
            .semantics {
                role = Role.Button
                contentDescription = if (batchProgress != null) {
                    t("Mise à jour en cours") + " (${batchProgress.first}/${batchProgress.second})"
                } else {
                    t("Tout mettre à jour") + " : $updatesCount " +
                        t("extension(s) avec nouvelle version disponible")
                }
            }
            .clickable(enabled = batchProgress == null, onClick = onUpdateAll),
        cornerRadius = 18.dp,
        contentPadding = PaddingValues(horizontal = if (dense) 10.dp else 14.dp, vertical = if (dense) 8.dp else 12.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(if (dense) 4.dp else 8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.size(38.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        if (batchProgress != null) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.5.dp,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                        } else {
                            Icon(
                                Icons.Filled.Download,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        if (batchProgress != null) {
                            t("Mise à jour en cours") + " (${batchProgress.first}/${batchProgress.second})"
                        } else {
                            t("Tout mettre à jour")
                        },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                    )
                    Text(
                        "$updatesCount " + t("extension(s) avec nouvelle version disponible"),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.width(8.dp))
                Surface(
                    color = MaterialTheme.colorScheme.primary,
                    shape = CircleShape,
                ) {
                    Text(
                        "$updatesCount",
                        color = MaterialTheme.colorScheme.onPrimary,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 5.dp),
                    )
                }
            }
            if (batchProgress != null && batchProgress.second > 0) {
                val frac = (batchProgress.first.toFloat() / batchProgress.second.toFloat()).coerceIn(0f, 1f)
                LinearProgressIndicator(
                    progress = { frac },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(RoundedCornerShape(50)),
                )
            }
        }
    }
}

@Composable
internal fun StoreRow(
    name: String,
    modifier: Modifier = Modifier,
    line: String,
    meta: String,
    iconUrl: String?,
    onClick: () -> Unit,
    trailing: @Composable () -> Unit,
    error: String? = null,
    badge: String? = null,
    formatTag: String? = null,
    enabledDot: Boolean? = null,
    tag: String? = null,
    // §14-I : dense = icône/padding réduits, description 1 ligne.
    dense: Boolean = false,
) {
    val hasError = !error.isNullOrBlank()
    val cardShape = RoundedCornerShape(18.dp)
    EsTonalCard(
        modifier = modifier
            .fillMaxWidth()
            .then(if (tag != null) Modifier.testTag(tag) else Modifier)
            .then(
                if (hasError) {
                    Modifier.border(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.45f), cardShape)
                } else {
                    Modifier
                },
            )
            .semantics {
                role = Role.Button
                contentDescription = listOfNotNull(
                    name,
                    line.takeIf { it.isNotBlank() },
                    meta.takeIf { it.isNotBlank() },
                    badge,
                    when (enabledDot) {
                        true -> t("Activée")
                        false -> t("Désactivée")
                        null -> null
                    },
                    error?.takeIf { it.isNotBlank() }?.let { t("Erreur") + " : $it" },
                ).joinToString(". ")
            }
            .clickable(onClick = onClick),
        cornerRadius = 18.dp,
        contentPadding = PaddingValues(horizontal = if (dense) 10.dp else 14.dp, vertical = if (dense) 8.dp else 12.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(if (dense) 4.dp else 8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(modifier = Modifier.size(if (dense) 40.dp else 52.dp)) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier.size(if (dense) 40.dp else 52.dp),
                    ) {
                        SafeAsyncImage(
                            url = iconUrl,
                            // Décorative : le nom est lu par la ligne entière.
                            contentDescription = null,
                            modifier = Modifier.size(if (dense) 40.dp else 52.dp).clip(RoundedCornerShape(14.dp)),
                            targetWidthDp = 52f, targetHeightDp = 52f,
                        )
                    }
                    if (enabledDot != null) {
                        val dotColor = when {
                            hasError -> MaterialTheme.colorScheme.error
                            enabledDot -> Color(0xFF34D399)
                            else -> MaterialTheme.colorScheme.outlineVariant
                        }
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .size(13.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.surface)
                                .padding(2.dp)
                                .clip(CircleShape)
                                .background(dotColor),
                        )
                    }
                }
                Spacer(Modifier.width(12.dp))
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            name,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        if (!formatTag.isNullOrBlank()) {
                            Surface(
                                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
                                shape = RoundedCornerShape(6.dp),
                            ) {
                                Text(
                                    formatTag,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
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
                            maxLines = if (dense) 1 else 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        if (meta.isNotBlank()) {
                            Text(
                                meta,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false),
                            )
                        }
                        if (!badge.isNullOrBlank()) {
                            Surface(
                                color = MaterialTheme.colorScheme.primaryContainer,
                                shape = RoundedCornerShape(6.dp),
                            ) {
                                Text(
                                    badge,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.width(4.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    trailing()
                }
            }
            if (hasError && error != null) {
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            Icons.Filled.ErrorOutline,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(15.dp),
                        )
                        Text(
                            error,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun StoreChip(
    label: String,
    selected: Boolean,
    leadingIcon: ImageVector? = null,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(50)
    Surface(
        color = if (selected) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        },
        shape = shape,
        border = BorderStroke(
            width = 1.dp,
            color = if (selected) {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
            } else {
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.38f)
            },
        ),
        modifier = Modifier
            .defaultMinSize(minHeight = 48.dp)
            .clip(shape)
            .semantics {
                role = Role.Button
                this.selected = selected
                contentDescription = label
                stateDescription = t(if (selected) "Sélectionné" else "Non sélectionné")
            }
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 13.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            if (leadingIcon != null) {
                Icon(
                    imageVector = leadingIcon,
                    contentDescription = null,
                    tint = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(14.dp),
                )
            }
            Text(
                label,
                maxLines = 1,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun ProgressiveStoreOptions(
    options: List<String>,
    preferred: Set<String>,
    content: @Composable (String) -> Unit,
) {
    var visibleCount by remember(options) { mutableStateOf(minOf(12, options.size)) }
    val orderedOptions = remember(options, preferred) {
        options.sortedByDescending { it in preferred }
    }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        androidx.compose.foundation.layout.FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            for (option in orderedOptions.take(visibleCount)) {
                content(option)
            }
        }
        if (visibleCount < orderedOptions.size) {
            TextButton(
                onClick = {
                    visibleCount = (visibleCount + 12).coerceAtMost(orderedOptions.size)
                },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(t("Afficher la suite") + " (${orderedOptions.size - visibleCount})")
            }
        }
    }
}

@Composable
internal fun EmptyStore(onAdd: () -> Unit) {
    EsTonalCard(
        cornerRadius = 22.dp,
        contentPadding = PaddingValues(20.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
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
        shape = RoundedCornerShape(24.dp),
        title = { Text(t("Ajouter un dépôt"), fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = repoUrl,
                    onValueChange = { repoUrl = it },
                    placeholder = { Text(t("index.json, URL GitHub, ou .js / .esx")) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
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
                Text(
                    t("Un dépôt fournit du code qui s'exécutera dans l'application : n'ajoutez que des dépôts en qui vous avez confiance."),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
                if (!hasDemoRepo) {
                    OutlinedButton(
                        onClick = {
                            onAdd(ExtensionsViewModel.DEMO_REPO_URL)
                            onDismiss()
                        },
                        shape = RoundedCornerShape(14.dp),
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
    val scroll = rememberScrollState()
    var dirty by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var visibleSettingsCount by remember(editing.pkg, editing.entries.size) {
        mutableStateOf(minOf(8, editing.entries.size))
    }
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
        shape = RoundedCornerShape(24.dp),
        // §largeur-reglages-extension : l'AlertDialog M3 se dimensionne sur son
        // contenu et restait tres etroit, ce qui tassait les libelles et les
        // curseurs sur deux ou trois lignes. On occupe desormais 96 % de la
        // largeur de la fenetre.
        modifier = Modifier
            .fillMaxWidth(0.96f)
            .testTag("ext_settings_dialog"),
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
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(editing.name, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Bold)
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
            // §defilement-reglages-extension : un plafond fixe (460.dp) depasse la
            // hauteur utile en paysage, en multifenetre ou sur petit ecran : le
            // contenu etait rogne et la fin de la liste inatteignable. On borne
            // desormais a la moitie de la hauteur reelle de la fenetre.
            val maxSheetHeight = (LocalConfiguration.current.screenHeightDp * 0.55f).dp
            Column(
                Modifier
                    .fillMaxWidth()
                    .heightIn(max = maxSheetHeight)
                    .verticalScroll(scroll),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                var lastCategory = ""
                editing.entries.take(visibleSettingsCount).forEach { entry ->
                    if (entry.category.isNotBlank() && entry.category != lastCategory) {
                        lastCategory = entry.category
                        Text(
                            t(entry.category),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    val current = dirty[entry.key] ?: entry.value
                    when {
                        entry.type == ExtensionSetting.Type.SWITCH -> {
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                shape = RoundedCornerShape(14.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(Modifier.weight(1f)) {
                                        Text(t(entry.title), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                                        entry.summary?.let {
                                            Text(
                                                it,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                    }
                                    Spacer(Modifier.width(8.dp))
                                    Switch(
                                        checked = current == "true",
                                        onCheckedChange = {
                                            viewModel.saveExtSetting(editing.pkg, entry.key, it.toString())
                                        },
                                    )
                                }
                            }
                        }

                        entry.type == ExtensionSetting.Type.LIST && entry.options.isNotEmpty() -> {
                            Column(Modifier.fillMaxWidth()) {
                                Text(t(entry.title), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                                entry.summary?.let {
                                    Text(
                                        it,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Spacer(Modifier.height(8.dp))
                                ProgressiveStoreOptions(
                                    options = entry.options,
                                    preferred = setOf(current),
                                ) { opt ->
                                    StoreChip(opt, current == opt) {
                                        viewModel.saveExtSetting(editing.pkg, entry.key, opt)
                                    }
                                }
                            }
                        }

                        entry.type == ExtensionSetting.Type.SLIDER -> {
                            val lo = minOf(entry.minValue, entry.maxValue)
                            val hi = maxOf(entry.minValue, entry.maxValue)
                            val numeric = current.toFloatOrNull()?.coerceIn(lo, hi) ?: lo
                            Column(Modifier.fillMaxWidth()) {
                                Row(Modifier.fillMaxWidth()) {
                                    Text(
                                        t(entry.title),
                                        style = MaterialTheme.typography.bodyLarge,
                                        fontWeight = FontWeight.Medium,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Text(
                                        if (numeric == numeric.toLong().toFloat()) {
                                            numeric.toLong().toString()
                                        } else {
                                            "%.1f".format(numeric)
                                        },
                                        style = MaterialTheme.typography.bodyLarge,
                                        fontWeight = FontWeight.Bold,
                                    )
                                }
                                entry.summary?.let {
                                    Text(
                                        it,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Slider(
                                    value = numeric,
                                    onValueChange = { value ->
                                        val step = entry.stepValue.takeIf { it > 0f } ?: 1f
                                        val snapped = lo +
                                            kotlin.math.round((value - lo) / step) * step
                                        val clean = snapped.coerceIn(lo, hi)
                                        viewModel.saveExtSetting(
                                            editing.pkg, entry.key,
                                            if (clean == clean.toLong().toFloat()) {
                                                clean.toLong().toString()
                                            } else {
                                                clean.toString()
                                            },
                                        )
                                    },
                                    valueRange = lo..hi,
                                    modifier = Modifier.fillMaxWidth()
                                        .testTag("ext_setting_slider_${entry.key}"),
                                )
                            }
                        }

                        entry.type == ExtensionSetting.Type.MULTI_LIST &&
                            entry.options.isNotEmpty() -> {
                            val selected = current.split(',')
                                .map { it.trim() }.filter { it.isNotBlank() }.toSet()
                            Column(Modifier.fillMaxWidth()) {
                                Text(
                                    t(entry.title),
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = FontWeight.Medium,
                                )
                                entry.summary?.let {
                                    Text(
                                        it,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Spacer(Modifier.height(8.dp))
                                ProgressiveStoreOptions(
                                    options = entry.options,
                                    preferred = selected,
                                ) { opt ->
                                    StoreChip(opt, opt in selected) {
                                        val next = if (opt in selected) {
                                            selected - opt
                                        } else {
                                            selected + opt
                                        }
                                        viewModel.saveExtSetting(
                                            editing.pkg, entry.key,
                                            entry.options.filter { it in next }
                                                .joinToString(","),
                                        )
                                    }
                                }
                            }
                        }

                        else -> {
                            OutlinedTextField(
                                value = current,
                                onValueChange = { dirty = dirty + (entry.key to it) },
                                label = { Text(t(entry.title), maxLines = 1, softWrap = false) },
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth(),
                                visualTransformation = if (entry.type == ExtensionSetting.Type.PASSWORD) {
                                    PasswordVisualTransformation()
                                } else {
                                    VisualTransformation.None
                                },
                                supportingText = if (entry.type == ExtensionSetting.Type.PASSWORD) {
                                    { Text(t("Secret : reste sur cet appareil, ne pas partager.")) }
                                } else {
                                    entry.summary?.let { { Text(it) } }
                                },
                            )
                        }
                    }
                }
                if (visibleSettingsCount < editing.entries.size) {
                    TextButton(
                        onClick = {
                            visibleSettingsCount =
                                (visibleSettingsCount + 8).coerceAtMost(editing.entries.size)
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("ext_settings_show_more"),
                    ) {
                        Text(
                            t("Afficher la suite") +
                                " (${editing.entries.size - visibleSettingsCount})",
                        )
                    }
                }
                OutlinedButton(
                    onClick = { dirty = emptyMap(); viewModel.resetExtSettings(editing.pkg) },
                    modifier = Modifier.heightIn(min = 48.dp)
                        .testTag("ext_settings_reset"),
                ) { Text(t("Réinitialiser les réglages de cette extension")) }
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
    /** §tranche14-O : bloc store (captures/versions/permissions/état). */
    screenshots: List<String> = emptyList(),
    installedVersionLabel: String? = null,
    availableVersionLabel: String? = null,
    storeStateLabel: String? = null,
    /** §tranche15-E : nouveautés déclarées, dites absentes si vides. */
    changelog: String = "",
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val github = dev.endlesssea.app.extensions.ExtensionOrigin.githubPage(sourceUrl)
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(24.dp),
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
        title = { Text(t(title), maxLines = 2, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = dev.endlesssea.app.ui.components.dialogContentMaxHeight(560.dp))
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = RoundedCornerShape(8.dp),
                    ) {
                        Text(
                            "v$version",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        )
                    }
                    if (!formatTag.isNullOrBlank()) {
                        Surface(
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            shape = RoundedCornerShape(8.dp),
                        ) {
                            Text(
                                formatTag,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            )
                        }
                    }
                    if (!sizeLabel.isNullOrBlank()) {
                        Text(
                            sizeLabel,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                if (origin.isNotBlank()) {
                    Text(origin, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                }
                if (description.isNotBlank()) {
                    Text(
                        description,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        t(dev.endlesssea.app.max13e.ExtensionsInsight.permissionsSummary(permissions)),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                    )
                }
                if (changelog.isNotBlank()) {
                    Text(
                        t("Nouveautés de cette version"),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        changelog,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else if (availableVersionLabel != null &&
                    availableVersionLabel != installedVersionLabel
                ) {
                    Text(
                        t("Le dépôt ne déclare pas les nouveautés de cette mise à jour."),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                dev.endlesssea.app.ui.plus.ExtensionStoreExtras(
                    screenshots = screenshots,
                    installedVersionLabel = installedVersionLabel,
                    availableVersionLabel = availableVersionLabel,
                    permissions = permissions,
                    stateLabel = storeStateLabel ?: "État inconnu",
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
    var visibleAnalyticsSources by remember(summary.perSource.size) {
        mutableStateOf(minOf(8, summary.perSource.size))
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(24.dp),
        title = { Text(t("Statistiques des extensions"), fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier.heightIn(max = dev.endlesssea.app.ui.components.dialogContentMaxHeight(420.dp)).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(t("Diagnostics anonymisés (Opt-In)"), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                            Text(
                                t("Désactivé par défaut · aucune URL, requête, titre, AdID ni donnée personnelle collectée."),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Switch(
                            checked = summary.optInEnabled,
                            onCheckedChange = onToggleOptIn,
                            modifier = Modifier.testTag("ext_analytics_opt_in_switch"),
                        )
                    }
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
                        summary.perSource.entries.take(visibleAnalyticsSources)
                            .forEach { (src, stats) ->
                            val srcRate = String.format(java.util.Locale.US, "%.0f %%", stats.successRatePercent)
                            Text(
                                "${src.label} : ${stats.successes}/${stats.attempts} ($srcRate)",
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                        if (visibleAnalyticsSources < summary.perSource.size) {
                            TextButton(
                                onClick = {
                                    visibleAnalyticsSources =
                                        (visibleAnalyticsSources + 8)
                                            .coerceAtMost(summary.perSource.size)
                                },
                                modifier = Modifier.fillMaxWidth()
                                    .testTag("ext_analytics_sources_show_more"),
                            ) {
                                Text(
                                    t("Afficher la suite") +
                                        " (${summary.perSource.size - visibleAnalyticsSources})",
                                )
                            }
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
    var visibleExtractorCount by remember(extractors.size, extractors.firstOrNull()?.extractorName) {
        mutableStateOf(minOf(6, extractors.size))
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(24.dp),
        title = { Text(t("Extracteurs transmis à l'app"), fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = dev.endlesssea.app.ui.components.dialogContentMaxHeight(440.dp))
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
                        shape = RoundedCornerShape(14.dp),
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
                    extractors.take(visibleExtractorCount).forEach { info ->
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
                    if (visibleExtractorCount < extractors.size) {
                        TextButton(
                            onClick = {
                                visibleExtractorCount =
                                    (visibleExtractorCount + 6).coerceAtMost(extractors.size)
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("shared_extractors_show_more"),
                        ) {
                            Text(
                                t("Afficher la suite") +
                                    " (${extractors.size - visibleExtractorCount})",
                            )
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
