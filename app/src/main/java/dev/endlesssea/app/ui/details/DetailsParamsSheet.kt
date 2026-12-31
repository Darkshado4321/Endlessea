@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package dev.endlesssea.app.ui.details

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.endlesssea.app.i18n.t

/**
 * « Paramètres de la fiche » fusionné :
 * regroupe confidentialité, édition titre/affiche, préférences audio/qualité/saut
 * propres à ce média, priorité serveurs, et actions rapides.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DetailsParamsSheet(
    viewModel: DetailsViewModel,
    onDismiss: () -> Unit,
    onOpenMetadataLookup: () -> Unit,
    onOpenServerOrder: () -> Unit,
    onOpenLocalTool: (String) -> Unit,
) {
    val state by viewModel.uiState.collectAsState()
    val privateOn by viewModel.privatePlayback.collectAsState()

    var titleDraft by remember(state.details?.title) { mutableStateOf(state.details?.title.orEmpty()) }
    var coverDraft by remember(state.details?.posterUrl) { mutableStateOf(state.details?.posterUrl.orEmpty()) }
    var synopsisDraft by remember(state.details?.synopsis) { mutableStateOf(state.details?.synopsis.orEmpty()) }
    var genresDraft by remember(state.details?.genres) { mutableStateOf(state.details?.genres.orEmpty().joinToString(", ")) }
    var yearDraft by remember(state.details?.year) { mutableStateOf(state.details?.year?.toString().orEmpty()) }
    var typeDraft by remember(state.details?.type) { mutableStateOf(state.details?.type ?: dev.endlesssea.extensions.api.model.MediaType.OTHER) }
    var audioPref by remember { mutableStateOf(viewModel.titleChoice("audioPref").orEmpty()) }
    var qualityPref by remember { mutableStateOf(viewModel.titleChoice("quality").orEmpty()) }
    var skipPref by remember { mutableStateOf(viewModel.titleChoice("skip").orEmpty()) }
    var megaPref by remember { mutableStateOf(viewModel.titleChoice("mega").orEmpty()) }

    // La feuille empruntait GlassCard et les couleurs par defaut de Material,
    // alors que la fiche est batie sur FrostedDetailCard et DetailsGlassPalette :
    // d'ou l'impression de deux applications differentes. On reprend ici la
    // langue visuelle de la fiche.
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = DetailsGlassPalette.FloatingBarBg,
        contentColor = DetailsGlassPalette.SoftText,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = LocalConfiguration.current.screenHeightDp.dp * 0.88f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                t("Paramètres de la fiche"),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = androidx.compose.ui.graphics.Color.White,
                modifier = Modifier.testTag("details_params_sheet_title"),
            )

            FrostedDetailCard(Modifier.fillMaxWidth(), cornerRadius = 18.dp, contentPadding = PaddingValues(14.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(t("Lecture privée"), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        Text(
                            t("Ne pas enregistrer la progression ni synchroniser les trackers"),
                            style = MaterialTheme.typography.bodySmall,
                            color = DetailsGlassPalette.MutedText,
                        )
                    }
                    Switch(checked = privateOn, onCheckedChange = { viewModel.setPrivatePlayback(it) })
                }
            }

            FrostedDetailCard(Modifier.fillMaxWidth(), cornerRadius = 18.dp, contentPadding = PaddingValues(14.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(t("Lecture propre à ce titre"), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    Text(t("Langue audio favorite"), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    // Les puces etaient dans un defilement horizontal : les
                    // dernieres (« Multi », « 480p ») etaient coupees au bord de
                    // l'ecran. Elles passent maintenant a la ligne.
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        listOf("" to "Défaut", "vostfr" to "VOSTFR", "vf" to "VF", "multi" to "Multi", "vo" to "VO").forEach { (id, label) ->
                            FilterChip(
                                selected = audioPref.equals(id, true),
                                onClick = { audioPref = id; viewModel.setTitleChoice("audioPref", id.ifBlank { null }) },
                                label = { Text(t(label)) },
                            )
                        }
                    }
                    Text(t("Qualité vidéo favorite"), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        listOf("" to "Auto", "1080p" to "1080p", "720p" to "720p", "480p" to "480p").forEach { (id, label) ->
                            FilterChip(
                                selected = qualityPref.equals(id, true),
                                onClick = { qualityPref = id; viewModel.setTitleChoice("quality", id.ifBlank { null }) },
                                label = { Text(t(label)) },
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = skipPref,
                            onValueChange = {
                                val clean = it.filter { ch -> ch.isDigit() }.take(3)
                                skipPref = clean
                                viewModel.setTitleChoice("skip", clean.ifBlank { null })
                            },
                            // Libelles courts et places au-dessus : « MegaSkip (s) »
                            // passait sur deux lignes et les deux champs
                            // n'avaient plus la meme hauteur.
                            label = { Text(t("Saut"), maxLines = 1, softWrap = false) },
                            suffix = { Text("s") },
                            placeholder = { Text(t("défaut")) },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                        OutlinedTextField(
                            value = megaPref,
                            onValueChange = {
                                val clean = it.filter { ch -> ch.isDigit() }.take(3)
                                megaPref = clean
                                viewModel.setTitleChoice("mega", clean.ifBlank { null })
                            },
                            label = { Text(t("Mégasaut"), maxLines = 1, softWrap = false) },
                            suffix = { Text("s") },
                            placeholder = { Text(t("défaut")) },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }

            FrostedDetailCard(Modifier.fillMaxWidth(), cornerRadius = 18.dp, contentPadding = PaddingValues(14.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(t("Métadonnées personnalisées"), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    OutlinedTextField(
                        value = titleDraft,
                        onValueChange = { titleDraft = it },
                        label = { Text(t("Titre affiché")) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = coverDraft,
                        onValueChange = { coverDraft = it },
                        label = { Text(t("URL / URI de l'affiche")) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = synopsisDraft,
                        onValueChange = { synopsisDraft = it },
                        label = { Text(t("Synopsis")) },
                        minLines = 3,
                        maxLines = 6,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = genresDraft,
                        onValueChange = { genresDraft = it },
                        label = { Text(t("Genres, séparés par des virgules")) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = yearDraft,
                        onValueChange = { yearDraft = it.filter(Char::isDigit).take(4) },
                        label = { Text(t("Année")) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        dev.endlesssea.extensions.api.model.MediaType.entries.forEach { type ->
                            FilterChip(
                                selected = typeDraft == type,
                                onClick = { typeDraft = type },
                                label = { Text(type.name.lowercase().replaceFirstChar(Char::uppercase)) },
                            )
                        }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        TextButton(onClick = { viewModel.updateCustomDisplay(null, null); onDismiss() }) {
                            Text(t("Réinitialiser"))
                        }
                        Button(onClick = {
                            viewModel.updateCustomDisplay(
                                titleDraft, coverDraft, synopsisDraft,
                                genresDraft.split(',').map(String::trim).filter(String::isNotBlank),
                                yearDraft.toIntOrNull(), typeDraft,
                            )
                            onDismiss()
                        }) {
                            Text(t("Appliquer"))
                        }
                    }
                }
            }

            FrostedDetailCard(Modifier.fillMaxWidth(), cornerRadius = 18.dp, contentPadding = PaddingValues(14.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(t("Outils rapides"), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { onDismiss(); onOpenMetadataLookup() }, modifier = Modifier.weight(1f)) {
                            Text(t("Métadonnées"), maxLines = 1)
                        }
                        if (!viewModel.isLocal) {
                            OutlinedButton(onClick = { onDismiss(); onOpenServerOrder() }, modifier = Modifier.weight(1f)) {
                                Text(t("Serveurs"), maxLines = 1)
                            }
                        } else {
                            OutlinedButton(onClick = { onDismiss(); onOpenLocalTool("source") }, modifier = Modifier.weight(1f)) {
                                Text(t("Lier fiche"), maxLines = 1)
                            }
                        }
                    }
                    // §serveur-principal : sans cette sortie, un serveur confirme
                    // par erreur ne pourrait plus jamais etre rechoisi.
                    if (!viewModel.isLocal && viewModel.hasConfirmedServer()) {
                        OutlinedButton(
                            onClick = { viewModel.forgetConfirmedServer() },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(t("Oublier le serveur principal de ce titre"), maxLines = 1)
                        }
                    }
                    HorizontalDivider(Modifier.padding(vertical = 4.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = { viewModel.markAllWatched(); onDismiss() }, modifier = Modifier.weight(1f)) {
                            Text(t("Tout marquer vu"))
                        }
                        TextButton(onClick = { viewModel.refreshTrailer(); onDismiss() }, modifier = Modifier.weight(1f)) {
                            Text(t("Bande-annonce"))
                        }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}
