package dev.endlesssea.app.refplus

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp

/**
 * §chantier F — composants UI **non branchés** des idées `refplus`
 * (références Forked). Ils ne sont appelés par aucun
 * écran existant : le parent les branchera là où les autres chantiers
 * auront fini (cartes d'accueil, fiche, bibliothèque). Chaque variante a
 * un aperçu, comme demandé pour les variantes d'interface.
 */

/** Badge audio SUB / DUB / DUAL + retard de doublage. */
@Composable
fun BadgeSubDub(etat: SubDubSuivi.EtatSerie, modifier: Modifier = Modifier) {
    val etiquette = SubDubSuivi.etiquette(etat)
    if (etiquette == SubDubSuivi.EtiquetteAudio.INCONNU) return
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        AssistChip(onClick = {}, label = { Text(etiquette.name) })
        SubDubSuivi.libelleRetard(etat)?.let { libelle ->
            AssistChip(onClick = {}, label = { Text(libelle) })
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun ApercuBadgeSubDub() {
    MaterialTheme {
        BadgeSubDub(SubDubSuivi.EtatSerie(episodesSub = 12, episodesDub = 9, enCours = true))
    }
}

/** Aperçu d'une section personnalisée avant enregistrement. */
@Composable
fun ApercuSectionPersonnalisee(
    section: SectionsPersonnalisees.Section,
    exemples: List<String>,
    modifier: Modifier = Modifier,
) {
    Card(modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(section.titre.ifBlank { "Nouvelle section" }, style = MaterialTheme.typography.titleMedium)
            val criteres = buildList {
                if (section.genres.isNotEmpty()) add("Genres : ${section.genres.joinToString(", ")}")
                if (section.tags.isNotEmpty()) add("Tags : ${section.tags.joinToString(", ")}")
                if (section.genresExclus.isNotEmpty()) add("Sans : ${section.genresExclus.joinToString(", ")}")
                if (section.requete.isNotBlank()) add("Recherche : « ${section.requete} »")
            }
            criteres.forEach { Text(it, style = MaterialTheme.typography.bodySmall) }
            if (exemples.isEmpty()) {
                Text(
                    "Aucun titre connu ne correspond pour l'instant.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                Text(
                    "Exemples : ${exemples.take(5).joinToString(" · ")}",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun ApercuSection() {
    MaterialTheme {
        ApercuSectionPersonnalisee(
            SectionsPersonnalisees.Section(
                titre = "Isekai Comedy",
                genres = listOf("comedy"),
                tags = listOf("isekai"),
            ),
            exemples = listOf("Titre A", "Titre B"),
        )
    }
}

/** Carte « suite manquée » avec son explication. */
@Composable
fun CarteSuiteManquee(proposition: SuitesManquees.Proposition, modifier: Modifier = Modifier) {
    Card(modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(proposition.nom, style = MaterialTheme.typography.titleMedium)
            Text(
                proposition.explication,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** Suggestion expliquée : le titre et le « parce que… ». */
@Composable
fun CarteSuggestionExpliquee(suggestion: SuggestionsExpliquees.Suggestion, modifier: Modifier = Modifier) {
    Card(modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(suggestion.candidat.nom, style = MaterialTheme.typography.titleMedium)
            Text(
                suggestion.explication,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** Objectif hebdomadaire doux : progression + retard éventuel. */
@Composable
fun CarteObjectifHebdo(
    objectif: ListesPersonnelles.ObjectifHebdo,
    jour: Long,
    modifier: Modifier = Modifier,
) {
    if (objectif.parSemaine <= 0) return
    val progression = ListesPersonnelles.progression(objectif, jour).toFloat()
    val retard = ListesPersonnelles.retard(objectif, jour)
    Card(modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                "Objectif de la semaine : ${objectif.vusCetteSemaine.size} / ${objectif.parSemaine}",
                style = MaterialTheme.typography.titleSmall,
            )
            LinearProgressIndicator(progress = { progression }, modifier = Modifier.fillMaxWidth())
            Text(
                when {
                    progression >= 1f -> "Objectif atteint, bravo."
                    retard > 0 -> "En retard de $retard pour tenir le rythme."
                    else -> "Dans le rythme."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun ApercuObjectif() {
    MaterialTheme {
        val lundi = ListesPersonnelles.lundiDe(20_800)
        CarteObjectifHebdo(
            ListesPersonnelles.ObjectifHebdo(
                parSemaine = 5,
                semaineDebutJour = lundi,
                vusCetteSemaine = listOf("a", "b"),
            ),
            jour = lundi + 2,
        )
    }
}

/** Code d'apparence à partager, avec son explication. */
@Composable
fun CarteCodeApparence(apparence: CodeApparence.Apparence, modifier: Modifier = Modifier) {
    Card(modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("Code d'apparence", style = MaterialTheme.typography.titleSmall)
            Text(
                CodeApparence.encoder(apparence),
                style = MaterialTheme.typography.headlineSmall,
            )
            Text(
                "Partagez ce code : il transporte ce look, rien d'autre. " +
                    "Un code mal recopié est refusé plutôt qu'appliqué à moitié.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
