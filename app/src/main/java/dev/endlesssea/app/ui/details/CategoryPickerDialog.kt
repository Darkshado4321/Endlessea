package dev.endlesssea.app.ui.details

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import dev.endlesssea.app.i18n.t

/**
 * Choix de la ou des listes de destination, a la maniere d'la référence.
 *
 * Jusqu'ici, « Ajouter a ma liste » rangeait le titre d'office dans une
 * categorie deduite de son type, sans jamais demander. Les categories
 * personnelles existaient deja mais n'etaient accessibles que depuis la
 * bibliotheque, apres coup.
 *
 * Plusieurs categories peuvent etre cochees pour un meme titre. « Modifier »
 * ouvre la creation d'une nouvelle categorie sans quitter la boite.
 */
@Composable
internal fun CategoryPickerDialog(
    categories: List<String>,
    initiallySelected: Set<String>,
    onDismiss: () -> Unit,
    onConfirm: (Set<String>) -> Unit,
    onCreateCategory: (String) -> Unit,
) {
    var selected by remember { mutableStateOf(initiallySelected) }
    var editing by remember { mutableStateOf(false) }
    var visibleCategories by remember(categories.size) {
        mutableStateOf(minOf(10, categories.size))
    }
    var newName by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("category_picker"),
        title = { Text(t("Définir la catégorie")) },
        text = {
            Column(
                Modifier
                    .heightIn(max = dev.endlesssea.app.ui.components.dialogContentMaxHeight(420.dp))
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                if (categories.isEmpty() && !editing) {
                    Text(
                        t("Aucune catégorie pour l'instant. Touchez « Modifier » pour en créer une."),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                val orderedCategories = categories.sortedByDescending { it in selected }
                orderedCategories.take(visibleCategories).forEach { name ->
                    val checked = name in selected
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable {
                                selected = if (checked) selected - name else selected + name
                            }
                            .padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(
                            checked = checked,
                            onCheckedChange = {
                                selected = if (checked) selected - name else selected + name
                            },
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(name, style = MaterialTheme.typography.bodyLarge)
                    }
                }
                if (visibleCategories < orderedCategories.size) {
                    TextButton(
                        onClick = {
                            visibleCategories = (visibleCategories + 10)
                                .coerceAtMost(orderedCategories.size)
                        },
                        modifier = Modifier.fillMaxWidth()
                            .testTag("category_picker_show_more"),
                    ) {
                        Text(t("Afficher la suite") +
                            " (${orderedCategories.size - visibleCategories})")
                    }
                }
                if (editing) {
                    Spacer(Modifier.width(8.dp))
                    OutlinedTextField(
                        value = newName,
                        onValueChange = { newName = it },
                        singleLine = true,
                        label = { Text(t("Nouvelle catégorie")) },
                        modifier = Modifier.fillMaxWidth().testTag("category_new_name"),
                    )
                    TextButton(
                        onClick = {
                            val clean = newName.trim()
                            if (clean.isNotBlank()) {
                                onCreateCategory(clean)
                                selected = selected + clean
                            }
                            newName = ""
                            editing = false
                        },
                        enabled = newName.isNotBlank(),
                    ) { Text(t("Créer")) }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(selected) },
                modifier = Modifier.testTag("category_confirm"),
            ) { Text(t("Valider")) }
        },
        dismissButton = {
            Row {
                TextButton(onClick = { editing = !editing }) { Text(t("Modifier")) }
                TextButton(onClick = onDismiss) { Text(t("Annuler")) }
            }
        },
    )
}
