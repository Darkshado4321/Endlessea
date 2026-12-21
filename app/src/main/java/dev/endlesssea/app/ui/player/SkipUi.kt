package dev.endlesssea.app.ui.player

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.endlesssea.app.skip.CustomSkipButton

/**
 * CRUD des boutons de saut personnalisés (créer, modifier nom/durée, activer, supprimer).
 */
@Composable
fun CustomSkipDialog(
    buttons: List<CustomSkipButton>,
    onAdd: (String, Int) -> Unit,
    onUpdate: (CustomSkipButton) -> Unit,
    onDelete: (Long) -> Unit,
    megaSkipSeconds: Int? = null,
    onEditMegaSkip: (() -> Unit)? = null,
    onDismiss: () -> Unit,
) {
    var editing by remember { mutableStateOf<CustomSkipButton?>(null) }
    var label by remember { mutableStateOf("") }
    var seconds by remember { mutableStateOf("85") }

    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = onDismiss) { Text(dev.endlesssea.app.i18n.t("Terminer")) } },
        title = { Text(dev.endlesssea.app.i18n.t("Boutons de saut")) },
        text = {
            Column(
                Modifier
                    .fillMaxWidth()
                    .heightIn(max = dev.endlesssea.app.ui.components.dialogContentMaxHeight(420.dp))
                    .verticalScroll(rememberScrollState()),
            ) {
                if (megaSkipSeconds != null && onEditMegaSkip != null) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                        modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp),
                    ) {
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    dev.endlesssea.app.i18n.t("Mégasaut rapide"),
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Text(
                                    "+${megaSkipSeconds}s ⏭",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            TextButton(
                                onClick = onEditMegaSkip,
                                modifier = Modifier.testTag("skip_dialog_edit_megaskip"),
                            ) {
                                Text(dev.endlesssea.app.i18n.t("Modifier"))
                            }
                        }
                    }
                }
                Text(
                    dev.endlesssea.app.i18n.t("Ces boutons restent disponibles hors-ligne (enregistrés sur l'appareil)."),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(10.dp))
                buttons.forEach { button ->
                    Row(
                        Modifier.fillMaxWidth().padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                dev.endlesssea.app.i18n.t(button.label),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = if (editing?.id == button.id) FontWeight.Bold else FontWeight.Normal,
                            )
                            Text(
                                button.human,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                        TextButton(
                            onClick = {
                                onUpdate(button.copy(enabled = !button.enabled))
                            },
                        ) { Text(if (button.enabled) "Actif" else "Inactif") }
                        Box(
                            Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .testTag("skip_edit_${button.id}")
                                .clickable {
                                    editing = button
                                    label = button.label
                                    seconds = button.seconds.toString()
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                Icons.Filled.Edit,
                                "Modifier",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                        Box(
                            Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .clickable {
                                    if (editing?.id == button.id) {
                                        editing = null
                                        label = ""
                                        seconds = "85"
                                    }
                                    onDelete(button.id)
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                Icons.Filled.Delete,
                                "Supprimer",
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                editing?.let { target ->
                    Text(
                        "${dev.endlesssea.app.i18n.t("Modification")} : ${target.label}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(bottom = 4.dp),
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = label,
                        onValueChange = { label = it.take(24) },
                        label = { Text(dev.endlesssea.app.i18n.t("Nom")) },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(8.dp))
                    OutlinedTextField(
                        value = seconds,
                        onValueChange = { seconds = it.filter { c -> c.isDigit() }.take(4) },
                        label = { Text(dev.endlesssea.app.i18n.t("Sec.")) },
                        singleLine = true,
                        modifier = Modifier.width(92.dp),
                    )
                }
                Spacer(Modifier.height(10.dp))
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(
                        onClick = {
                            val secValue = (seconds.toIntOrNull() ?: 85).coerceIn(1, 3600)
                            val cleanLabel = label.trim().ifBlank { "Saut" }
                            val currentEditing = editing
                            if (currentEditing != null) {
                                onUpdate(currentEditing.copy(label = cleanLabel, seconds = secValue))
                                editing = null
                            } else {
                                onAdd(cleanLabel, secValue)
                            }
                            label = ""
                            seconds = "85"
                        },
                        modifier = Modifier.testTag("skip_submit_button"),
                    ) {
                        Icon(if (editing != null) Icons.Filled.Check else Icons.Filled.Add, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(dev.endlesssea.app.i18n.t(if (editing != null) "Enregistrer" else "Ajouter"))
                    }
                    if (editing != null) {
                        TextButton(onClick = { editing = null; label = ""; seconds = "85" }) {
                            Text(dev.endlesssea.app.i18n.t("Annuler"))
                        }
                    }
                    listOf(15, 30, 85, 90, 120).forEach { preset ->
                        TextButton(onClick = { seconds = preset.toString() }) { Text("${preset}s") }
                    }
                }
            }
        },
    )
}
