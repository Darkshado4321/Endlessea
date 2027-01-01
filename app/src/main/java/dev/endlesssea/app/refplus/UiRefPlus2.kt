package dev.endlesssea.app.refplus

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp

/**
 * §chantier F — composants UI **non branchés**, second lot
 *. Aucun écran existant ne les appelle ;
 * aperçus fournis pour chaque variante, comme demandé.
 */

/** Rangée d'espaces média, espace courant sélectionné. */
@Composable
fun RangeeEspaces(
    espaces: List<EspacesMedia.Espace>,
    courantId: String,
    onChoisir: (EspacesMedia.Espace) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        espaces.filter { it.actif }.sortedBy { it.ordre }.forEach { espace ->
            FilterChip(
                selected = espace.id == courantId,
                onClick = { onChoisir(espace) },
                label = { Text(espace.titre) },
            )
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun ApercuEspaces() {
    MaterialTheme {
        RangeeEspaces(
            espaces = EspacesMedia.INTEGRES + EspacesMedia.Espace(
                id = "vf", titre = "Anime VF",
                types = setOf(EspacesMedia.TypeContenu.ANIME),
                langues = setOf("fr"), ordre = 4,
            ),
            courantId = "vf",
            onChoisir = {},
        )
    }
}

/** En-tête de section de recherche par source, avec compteur. */
@Composable
fun EnteteSectionRecherche(nomSource: String, nombre: Int, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        Text(nomSource, style = MaterialTheme.typography.titleSmall)
        Text(
            "  ($nombre)",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** Carte de confirmation d'un gros changement de sync. */
@Composable
fun CarteGrosChangement(
    changement: GardeSync.GrosChangement,
    modifier: Modifier = Modifier,
) {
    Card(modifier.fillMaxWidth()) {
        androidx.compose.foundation.layout.Column(
            Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text("Cette synchronisation retirerait beaucoup", style = MaterialTheme.typography.titleMedium)
            if (changement.titresRetires > 0) {
                Text(
                    "${changement.titresRetires} titres sur ${changement.titresBibliotheque} " +
                        "quitteraient la bibliothèque.",
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            if (changement.episodesDevus > 0) {
                Text(
                    "${changement.episodesDevus} épisodes vus redeviendraient non vus.",
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            if (changement.noms.isNotEmpty()) {
                Text(
                    "Par exemple : ${changement.noms.joinToString(", ")}…",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(
                "Rien n'a été appliqué. Vous pouvez garder ce que contient cet " +
                    "appareil, ou laisser passer après une sauvegarde.",
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun ApercuGrosChangement() {
    MaterialTheme {
        CarteGrosChangement(
            GardeSync.GrosChangement(
                titresRetires = 30,
                titresBibliotheque = 100,
                episodesDevus = 120,
                noms = listOf("Titre A", "Titre B"),
            ),
        )
    }
}
