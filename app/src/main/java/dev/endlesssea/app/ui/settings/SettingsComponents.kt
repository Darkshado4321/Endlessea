@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package dev.endlesssea.app.ui.settings

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.repeatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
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
import dev.endlesssea.app.i18n.t
import dev.endlesssea.app.ui.components.glass
import dev.endlesssea.app.max13f.esHeading
import dev.endlesssea.app.ui.motion.motionClickable
import dev.endlesssea.extensions.api.model.ExtensionSetting

@Composable
internal fun SettingsSectionTitle(title: String) {
    // §reglages-uniformes : en-tete de groupe aligne sur la geometrie des
    // references — texte normal plutot que capitales criardes, 14 dp au-dessus
    // et 8 en dessous pour separer nettement les familles.
    Text(
        text = t(title),
        style = MaterialTheme.typography.bodyMedium,
        fontWeight = FontWeight.Medium,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 8.dp)
            .esHeading(),
    )
}

@Composable
internal fun SettingsGlassCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp)
            .glass(cornerRadius = 20.dp),
        color = Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        Column(content = content)
    }
}

@Composable
internal fun SettingsDivider() {
    HorizontalDivider(
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
        modifier = Modifier.padding(horizontal = 14.dp),
    )
}

@Composable
internal fun SettingsExpandableCard(
    title: String,
    subtitle: String,
    tag: String,
    initiallyExpanded: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    var expanded by remember { mutableStateOf(initiallyExpanded) }
    SettingsGlassCard(modifier = Modifier.testTag(tag)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .semantics {
                    role = Role.Button
                    contentDescription = t(title) + ". " + t(subtitle)
                    stateDescription = t(if (expanded) "Développé" else "Réduit")
                }
                .clickable { expanded = !expanded }
                .padding(horizontal = 16.dp, vertical = 14.dp)
                .testTag("${tag}_header"),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    t(title),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                if (subtitle.isNotBlank()) {
                    Text(
                        t(subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Spacer(Modifier.width(8.dp))
            Icon(
                imageVector = if (expanded) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
                contentDescription = t(if (expanded) "Réduire" else "Développer"),
                tint = MaterialTheme.colorScheme.primary,
            )
        }
        androidx.compose.animation.AnimatedVisibility(visible = expanded) {
            Column(Modifier.fillMaxWidth()) {
                SettingsDivider()
                content()
            }
        }
    }
}

@Composable
internal fun SettingsCategoryDoor(
    tag: String,
    icon: ImageVector,
    title: String,
    subtitle: String,
    badge: String? = null,
    selected: Boolean = false,
    onClick: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("settings_door_$tag")
            .semantics {
                role = Role.Button
                this.selected = selected
                contentDescription = listOfNotNull(
                    t(title), t(subtitle), badge,
                    if (selected) t("Catégorie ouverte") else null,
                ).joinToString(". ")
            }
            .glass(cornerRadius = 18.dp)
            .motionClickable(onClick = onClick),
        shape = RoundedCornerShape(18.dp),
        color = Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    icon,
                    // Décorative : le titre est déjà lu par la porte entière.
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        t(title),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (!badge.isNullOrBlank()) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        ) {
                            Text(
                                badge,
                                style = MaterialTheme.typography.labelSmall,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            )
                        }
                    }
                }
                Text(
                    t(subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.width(6.dp))
            Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/**
 * Tag de la ligne a mettre en evidence apres un saut depuis la recherche.
 *
 * §surlignage-recherche : un resultat de recherche ouvrait la bonne page,
 * puis abandonnait l'utilisateur devant une liste longue, a lui de retrouver
 * la ligne a l'oeil. la référence fait clignoter brievement la ligne visee ;
 * on reprend ce principe. Le tag transite par un CompositionLocal plutot que
 * par un parametre, pour que les neuf sections en profitent sans toucher a
 * aucune d'elles : seules les deux lignes partagees ci-dessous le lisent.
 */
internal val LocalSettingsHighlight = androidx.compose.runtime.compositionLocalOf<String?> { null }

/**
 * Fond clignotant d'une ligne visee : cinq battements de 200 ms vers
 * onBackground a 12 %, puis retour au transparent.
 */
@Composable
private fun highlightBackground(tag: String?): Color {
    val wanted = LocalSettingsHighlight.current
    val isTarget = tag != null && tag == wanted
    val lit = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.12f)
    // ES-164 : mouvement réduit = surlignage statique, aucun clignotement.
    val motion = dev.endlesssea.app.ui.motion.LocalAppMotion.current
    val color by animateColorAsState(
        targetValue = if (isTarget) lit else Color.Transparent,
        animationSpec = when {
            !motion.enabled -> tween(0)
            isTarget -> repeatable(5, tween(200), RepeatMode.Reverse)
            else -> tween(200)
        },
        label = "settingsHighlight",
    )
    return color
}

@Composable
internal fun SettingsActionRow(
    title: String,
    subtitle: String? = null,
    tag: String? = null,
    onClick: () -> Unit,
) {
    val highlight = highlightBackground(tag)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (tag != null) Modifier.testTag(tag) else Modifier)
            .background(highlight)
            .semantics {
                role = Role.Button
                contentDescription = listOfNotNull(t(title), subtitle?.let { t(it) })
                    .joinToString(". ")
            }
            .motionClickable(onClick = onClick)
            .sizeIn(minHeight = 56.dp)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                t(title),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    t(subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Icon(
            Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
internal fun SettingsSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    tag: String? = null,
    enabled: Boolean = true,
    onCheckedChange: (Boolean) -> Unit,
) {
    val alpha = if (enabled) 1f else 0.48f
    val highlight = highlightBackground(tag)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (tag != null) Modifier.testTag(tag) else Modifier)
            .background(highlight)
            // Un seul arrêt D-pad/TalkBack pour toute la ligne (avant : la
            // ligne ET l'interrupteur étaient focalisables séparément).
            .toggleable(
                value = checked,
                enabled = enabled,
                role = Role.Switch,
                onValueChange = onCheckedChange,
            )
            .semantics {
                contentDescription = t(title) + ". " + t(subtitle)
                stateDescription = t(if (checked) "Activé" else "Désactivé")
            }
            .sizeIn(minHeight = 56.dp)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                t(title),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = alpha),
                maxLines = 2,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
            )
            Text(
                t(subtitle),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = alpha),
            )
        }
        Spacer(Modifier.width(10.dp))
        Switch(checked = checked, onCheckedChange = null, enabled = enabled)
    }
}

@Composable
internal fun GenreManagerDialog(
    genres: List<GenreUi>,
    viewModel: SettingsViewModel,
    onClose: () -> Unit,
) {
    var newGenre by remember { mutableStateOf("") }
    var renameTarget by remember { mutableStateOf<GenreUi?>(null) }
    var renameText by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onClose,
        confirmButton = {
            TextButton(
                onClick = onClose,
                modifier = Modifier.testTag("genre_dialog_done_button"),
            ) { Text(t("Terminé")) }
        },
        title = { Text(t("Genres")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = newGenre,
                        onValueChange = { newGenre = it },
                        placeholder = { Text(t("Nouveau genre…")) },
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("new_genre_input"),
                    )
                    IconButton(
                        onClick = { viewModel.addGenre(newGenre); newGenre = "" },
                        modifier = Modifier.testTag("add_genre_button"),
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = t("Ajouter"))
                    }
                }
                LazyColumn(Modifier.height(260.dp)) {
                    items(genres, key = { it.id }) { genre ->
                        Row(
                            Modifier.fillMaxWidth().padding(vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            IconButton(onClick = { viewModel.moveGenre(genre.id, -1) }) {
                                Icon(Icons.Filled.KeyboardArrowUp, contentDescription = t("Monter"))
                            }
                            IconButton(onClick = { viewModel.moveGenre(genre.id, +1) }) {
                                Icon(Icons.Filled.KeyboardArrowDown, contentDescription = t("Descendre"))
                            }
                            Column(
                                Modifier
                                    .weight(1f)
                                    .clickable { renameTarget = genre; renameText = genre.name },
                            ) {
                                Text(
                                    t(genre.name),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    "${if (genre.visible) "visible" else "masqué"} · #${genre.position}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Switch(
                                checked = genre.visible,
                                onCheckedChange = { viewModel.toggleGenre(genre.id, it) },
                            )
                            IconButton(onClick = { viewModel.deleteGenre(genre.id) }) {
                                Icon(
                                    Icons.Filled.Clear,
                                    contentDescription = t("Supprimer"),
                                    tint = MaterialTheme.colorScheme.error,
                                )
                            }
                        }
                    }
                }
            }
        },
    )

    renameTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            confirmButton = {
                Button(onClick = { viewModel.renameGenre(target.id, renameText); renameTarget = null }) {
                    Text(t("Renommer"))
                }
            },
            dismissButton = {
                TextButton(onClick = { renameTarget = null }) { Text(t("Annuler")) }
            },
            title = { Text(t("Renommer le genre")) },
            text = {
                OutlinedTextField(
                    value = renameText,
                    onValueChange = { renameText = it },
                    singleLine = true,
                )
            },
        )
    }
}

@Composable
internal fun ExtensionSettingsDialog(
    editing: ExtSettingsUi,
    onSave: (pkg: String, key: String, value: String) -> Unit,
    onDismiss: () -> Unit,
    onReset: (pkg: String) -> Unit = {},
) {
    var visibleSettingsCount by remember(editing.pkg, editing.entries.size) {
        mutableStateOf(minOf(8, editing.entries.size))
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = onDismiss) { Text(t("Fermer")) } },
        title = { Text("${t("Réglages")} — ${editing.name}") },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = dev.endlesssea.app.ui.components.dialogContentMaxHeight(440.dp))
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                var lastCategory = ""
                editing.entries.take(visibleSettingsCount).forEach { entry ->
                    if (entry.category.isNotBlank() && entry.category != lastCategory) {
                        lastCategory = entry.category
                        Text(
                            t(entry.category),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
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
                                    checked = entry.value == "true",
                                    onCheckedChange = { onSave(editing.pkg, entry.key, it.toString()) },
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
                                Spacer(Modifier.height(4.dp))
                                ProgressiveSettingOptions(
                                    entry.options,
                                    preferred = setOf(entry.value),
                                ) { opt ->
                                    FilterChip(
                                        selected = entry.value == opt,
                                        onClick = { onSave(editing.pkg, entry.key, opt) },
                                        label = { Text(opt, maxLines = 1, softWrap = false) },
                                    )
                                }
                            }
                        }
                        entry.type == ExtensionSetting.Type.SLIDER -> {
                            val lo = minOf(entry.minValue, entry.maxValue)
                            val hi = maxOf(entry.minValue, entry.maxValue)
                            val numeric = entry.value.toFloatOrNull()
                                ?.coerceIn(lo, hi) ?: lo
                            Column(Modifier.fillMaxWidth()) {
                                Text(
                                    t(entry.title) + " : " +
                                        if (numeric == numeric.toLong().toFloat()) {
                                            numeric.toLong().toString()
                                        } else {
                                            "%.1f".format(numeric)
                                        },
                                    style = MaterialTheme.typography.bodyLarge,
                                )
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
                                        val clean = (lo + kotlin.math.round(
                                            (value - lo) / step,
                                        ) * step).coerceIn(lo, hi)
                                        onSave(
                                            editing.pkg, entry.key,
                                            if (clean == clean.toLong().toFloat()) {
                                                clean.toLong().toString()
                                            } else {
                                                clean.toString()
                                            },
                                        )
                                    },
                                    valueRange = lo..hi,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }
                        entry.type == ExtensionSetting.Type.MULTI_LIST &&
                            entry.options.isNotEmpty() -> {
                            val selected = entry.value.split(',')
                                .map { it.trim() }.filter { it.isNotBlank() }.toSet()
                            Column(Modifier.fillMaxWidth()) {
                                Text(t(entry.title), style = MaterialTheme.typography.bodyLarge)
                                entry.summary?.let {
                                    Text(
                                        it,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Spacer(Modifier.height(4.dp))
                                ProgressiveSettingOptions(
                                    entry.options,
                                    preferred = selected,
                                ) { opt ->
                                    FilterChip(
                                        selected = opt in selected,
                                        onClick = {
                                            val next = if (opt in selected) {
                                                selected - opt
                                            } else {
                                                selected + opt
                                            }
                                            onSave(
                                                editing.pkg, entry.key,
                                                entry.options.filter { it in next }
                                                    .joinToString(","),
                                            )
                                        },
                                        label = { Text(opt, maxLines = 1, softWrap = false) },
                                    )
                                }
                            }
                        }
                        else -> {
                            var text by remember(entry.key) { mutableStateOf(entry.value) }
                            OutlinedTextField(
                                value = text,
                                onValueChange = { text = it },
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
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                                TextButton(
                                    onClick = { onSave(editing.pkg, entry.key, text) },
                                    enabled = text != entry.value,
                                ) { Text(t("Enregistrer")) }
                            }
                        }
                    }
                }
                if (visibleSettingsCount < editing.entries.size) {
                    TextButton(
                        onClick = {
                            visibleSettingsCount =
                                (visibleSettingsCount + 8).coerceAtMost(editing.entries.size)
                        },
                        modifier = Modifier.fillMaxWidth()
                            .testTag("settings_extension_show_more"),
                    ) {
                        Text(t("Afficher la suite") + " (${editing.entries.size - visibleSettingsCount})")
                    }
                }
                if (editing.entries.any { it.type == ExtensionSetting.Type.PASSWORD }) {
                    Text(
                        t("Les champs masqués sont des secrets : ils restent sur cet appareil, ne les partagez pas."),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                OutlinedButton(
                    onClick = { onReset(editing.pkg) },
                    modifier = Modifier.heightIn(min = 48.dp),
                ) { Text(t("Réinitialiser les réglages de cette extension")) }
                Text(
                    t("Pris en compte par la source à la prochaine ouverture de catalogue."),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
    )
}

@Composable
private fun ProgressiveSettingOptions(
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

/**
 * Correspondance requête/champs, sans accents, tous les mots requis.
 * Délègue à la normalisation partagée du catalogue (une seule règle).
 */
internal fun matchesSettingsQuery(query: String, vararg fields: String): Boolean {
    val tokens = settingsTokens(query)
    if (tokens.isEmpty()) return true
    val haystack = normalizeSettingsText(fields.joinToString(" "))
    return tokens.all { it in haystack }
}
