@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package dev.endlesssea.app.ui.details

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material3.AlertDialog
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.endlesssea.app.i18n.t
import dev.endlesssea.app.max13a.MaterialPickerSection
import dev.endlesssea.app.max13a.Max13aPrefs
import dev.endlesssea.app.max13a.Max13aToggle
import dev.endlesssea.app.max13a.rememberMax13aBool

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
    episodeViewMode: DetailsVariant.EpisodeViewMode,
    onEpisodeViewModeChange: (DetailsVariant.EpisodeViewMode) -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val privateOn by viewModel.privatePlayback.collectAsStateWithLifecycle()

    var titleDraft by remember(state.details?.title) { mutableStateOf(state.details?.title.orEmpty()) }
    var coverDraft by remember(state.details?.posterUrl) { mutableStateOf(state.details?.posterUrl.orEmpty()) }
    var synopsisDraft by remember(state.details?.synopsis) { mutableStateOf(state.details?.synopsis.orEmpty()) }
    var yearDraft by remember(state.details?.year) { mutableStateOf(state.details?.year?.toString().orEmpty()) }
    var genresDraft by remember(state.details?.genres) { mutableStateOf(state.details?.genres?.joinToString(", ").orEmpty()) }
    var studiosDraft by remember(state.details?.studios) { mutableStateOf(state.details?.studios?.joinToString(", ").orEmpty()) }
    var statusDraft by remember(state.details?.status) { mutableStateOf(state.details?.status?.name.orEmpty()) }
    var altTitlesDraft by remember(state.details?.altTitles) { mutableStateOf(state.details?.altTitles?.joinToString(", ").orEmpty()) }
    var bannerDraft by remember(state.details?.bannerUrl) { mutableStateOf(state.details?.bannerUrl.orEmpty()) }
    var languagesDraft by remember(state.details?.languages) { mutableStateOf(state.details?.languages?.joinToString(", ") { it.name }.orEmpty()) }
    var episodeCountDraft by remember(state.details?.episodeCount) { mutableStateOf(state.details?.episodeCount?.toString().orEmpty()) }
    var durationDraft by remember(state.details?.durationMin) { mutableStateOf(state.details?.durationMin?.toString().orEmpty()) }
    var ratingDraft by remember(state.details?.rating) { mutableStateOf(state.details?.rating?.toString().orEmpty()) }
    var externalIdsDraft by remember(state.details?.externalIds) { mutableStateOf(org.json.JSONObject(state.details?.externalIds.orEmpty()).toString()) }
    var metadataEdited by remember { mutableStateOf(false) }
    var confirmDismiss by remember { mutableStateOf(false) }
    var confirmReset by remember { mutableStateOf(false) }
    var afterConfirmedDismiss by remember { mutableStateOf<(() -> Unit)?>(null) }
    val validation = validateMetadataInputs(
        year = yearDraft,
        episodeCount = episodeCountDraft,
        duration = durationDraft,
        rating = ratingDraft,
        status = statusDraft,
        externalIds = externalIdsDraft,
    )
    val requestDismiss = {
        afterConfirmedDismiss = null
        if (metadataEdited) confirmDismiss = true else onDismiss()
    }
    val dismissThen: (() -> Unit) -> Unit = { action ->
        if (metadataEdited) {
            afterConfirmedDismiss = action
            confirmDismiss = true
        } else {
            onDismiss()
            action()
        }
    }
    val context = LocalContext.current
    val coverPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            runCatching { context.contentResolver.takePersistableUriPermission(uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            coverDraft = uri.toString()
            metadataEdited = true
        }
    }
    var audioPref by remember { mutableStateOf(viewModel.titleChoice("audioPref").orEmpty()) }
    var qualityPref by remember { mutableStateOf(viewModel.titleChoice("quality").orEmpty()) }
    var skipPref by remember { mutableStateOf(viewModel.titleChoice("skip").orEmpty()) }
    var megaPref by remember { mutableStateOf(viewModel.titleChoice("mega").orEmpty()) }

    // La feuille empruntait GlassCard et les couleurs par defaut de Material,
    // alors que la fiche est batie sur FrostedDetailCard et DetailsGlassPalette :
    // d'ou l'impression de deux applications differentes. On reprend ici la
    // langue visuelle de la fiche.
    ModalBottomSheet(
        onDismissRequest = requestDismiss,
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
                color = DetailsGlassPalette.SoftText,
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
                    Text(t("Affichage des épisodes"), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    EpisodeViewModeBar(mode = episodeViewMode, onSelect = onEpisodeViewModeChange)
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
                    Text(t("Modifier les métadonnées"), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    OutlinedTextField(
                        value = titleDraft,
                        onValueChange = { titleDraft = it; metadataEdited = true },
                        label = { Text(t("Titre affiché")) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = altTitlesDraft,
                        onValueChange = { altTitlesDraft = it; metadataEdited = true },
                        label = { Text(t("Noms alternatifs, séparés par des virgules")) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = synopsisDraft,
                        onValueChange = { synopsisDraft = it; metadataEdited = true },
                        label = { Text(t("Résumé")) },
                        minLines = 3,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = yearDraft,
                        onValueChange = { yearDraft = it.filter(Char::isDigit).take(4); metadataEdited = true },
                        label = { Text(t("Année")) },
                        isError = validation.yearError != null,
                        supportingText = validation.yearError?.let { message -> { Text(t(message)) } },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = genresDraft,
                        onValueChange = { genresDraft = it; metadataEdited = true },
                        label = { Text(t("Genres, séparés par des virgules")) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = studiosDraft,
                        onValueChange = { studiosDraft = it; metadataEdited = true },
                        label = { Text(t("Studios, séparés par des virgules")) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = statusDraft,
                        onValueChange = { statusDraft = it.uppercase().take(24); metadataEdited = true },
                        label = { Text(t("Statut (ONGOING, COMPLETED, UPCOMING…)")) },
                        isError = validation.statusError != null,
                        supportingText = validation.statusError?.let { message -> { Text(t(message)) } },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = languagesDraft,
                        onValueChange = { languagesDraft = it.uppercase(); metadataEdited = true },
                        label = { Text(t("Langues (VF, VOSTFR, VO…)")) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = episodeCountDraft,
                            onValueChange = { episodeCountDraft = it.filter(Char::isDigit).take(5); metadataEdited = true },
                            label = { Text(t("Épisodes")) },
                            isError = validation.episodeCountError != null,
                            supportingText = validation.episodeCountError?.let { message -> { Text(t(message)) } },
                            singleLine = true, modifier = Modifier.weight(1f),
                        )
                        OutlinedTextField(
                            value = durationDraft,
                            onValueChange = { durationDraft = it.filter(Char::isDigit).take(4); metadataEdited = true },
                            label = { Text(t("Durée (min)")) },
                            isError = validation.durationError != null,
                            supportingText = validation.durationError?.let { message -> { Text(t(message)) } },
                            singleLine = true, modifier = Modifier.weight(1f),
                        )
                        OutlinedTextField(
                            value = ratingDraft,
                            onValueChange = { ratingDraft = it.filter { ch -> ch.isDigit() || ch == '.' }.take(4); metadataEdited = true },
                            label = { Text(t("Note")) },
                            isError = validation.ratingError != null,
                            supportingText = validation.ratingError?.let { message -> { Text(t(message)) } },
                            singleLine = true, modifier = Modifier.weight(1f),
                        )
                    }
                    OutlinedTextField(
                        value = externalIdsDraft,
                        onValueChange = { externalIdsDraft = it; metadataEdited = true },
                        label = { Text(t("Identifiants externes (JSON)")) },
                        isError = validation.externalIdsError != null,
                        supportingText = validation.externalIdsError?.let { message -> { Text(t(message)) } },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = bannerDraft,
                        onValueChange = { bannerDraft = it; metadataEdited = true },
                        label = { Text(t("URL de la bannière")) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = coverDraft,
                        onValueChange = { coverDraft = it; metadataEdited = true },
                        label = { Text(t("URL / URI de l'affiche")) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedButton(
                        onClick = { coverPicker.launch(arrayOf("image/*")) },
                        modifier = Modifier.fillMaxWidth().testTag("details_cover_import"),
                    ) { Text(t("Importer une image depuis l’appareil")) }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        TextButton(onClick = { confirmReset = true }) {
                            Text(t("Réinitialiser"))
                        }
                        Button(
                            enabled = validation.isValid,
                            onClick = {
                                viewModel.updateCustomMetadata(MetadataEditDraft(
                                    title = titleDraft, coverUri = coverDraft, synopsis = synopsisDraft,
                                    year = yearDraft.toIntOrNull(), genres = csvMetadata(genresDraft),
                                    studios = csvMetadata(studiosDraft), status = statusDraft,
                                    altTitles = csvMetadata(altTitlesDraft), bannerUrl = bannerDraft,
                                    languages = csvMetadata(languagesDraft),
                                    episodeCount = episodeCountDraft.toIntOrNull(),
                                    durationMin = durationDraft.toIntOrNull(), rating = ratingDraft.toDoubleOrNull(),
                                    externalIds = externalIdsMetadataOrNull(externalIdsDraft),
                                ))
                                metadataEdited = false
                                onDismiss()
                            },
                        ) {
                            Text(t("Appliquer"))
                        }
                    }
                }
            }

            FrostedDetailCard(Modifier.fillMaxWidth(), cornerRadius = 18.dp, contentPadding = PaddingValues(14.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(t("Outils rapides"), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { dismissThen(onOpenMetadataLookup) }, modifier = Modifier.weight(1f)) {
                            Text(t("Métadonnées"), maxLines = 1)
                        }
                        if (!viewModel.isLocal) {
                            OutlinedButton(onClick = { dismissThen(onOpenServerOrder) }, modifier = Modifier.weight(1f)) {
                                Text(t("Serveurs"), maxLines = 1)
                            }
                        } else {
                            OutlinedButton(onClick = { dismissThen { onOpenLocalTool("source") } }, modifier = Modifier.weight(1f)) {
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
                        TextButton(onClick = { dismissThen { viewModel.markAllWatched() } }, modifier = Modifier.weight(1f)) {
                            Text(t("Tout marquer vu"))
                        }
                        TextButton(onClick = { dismissThen { viewModel.refreshTrailer() } }, modifier = Modifier.weight(1f)) {
                            Text(t("Bande-annonce"))
                        }
                    }
                }
            }
            // §max13-A : bilan de progression + matériau des cartes.
            FrostedDetailCard(Modifier.fillMaxWidth(), cornerRadius = 18.dp, contentPadding = PaddingValues(14.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    val (progressOn, setProgressOn) =
                        rememberMax13aBool(Max13aPrefs.KEY_DETAILS_PROGRESS)
                    Max13aToggle(
                        "Bilan de progression sur la fiche",
                        "Épisodes vus, temps restant estimé et prochain épisode non vu.",
                        progressOn, setProgressOn, "max13a_details_progress_toggle",
                    )
                    MaterialPickerSection()
                }
            }
            Spacer(Modifier.height(8.dp))
        }
    }

    if (confirmDismiss) {
        AlertDialog(
            onDismissRequest = { confirmDismiss = false; afterConfirmedDismiss = null },
            title = { Text(t("Modifications non enregistrées")) },
            text = { Text(t("Abandonner les changements apportés aux métadonnées de cette fiche ?")) },
            confirmButton = {
                TextButton(onClick = {
                    val next = afterConfirmedDismiss
                    afterConfirmedDismiss = null
                    confirmDismiss = false
                    metadataEdited = false
                    onDismiss()
                    next?.invoke()
                }) { Text(t("Abandonner")) }
            },
            dismissButton = {
                TextButton(onClick = {
                    confirmDismiss = false
                    afterConfirmedDismiss = null
                }) { Text(t("Continuer l’édition")) }
            },
        )
    }

    if (confirmReset) {
        AlertDialog(
            onDismissRequest = { confirmReset = false },
            title = { Text(t("Réinitialiser les métadonnées")) },
            text = { Text(t("Supprimer toutes les personnalisations locales de cette fiche ?")) },
            confirmButton = {
                TextButton(onClick = {
                    confirmReset = false
                    metadataEdited = false
                    viewModel.updateCustomMetadata(MetadataEditDraft())
                    onDismiss()
                }) { Text(t("Réinitialiser")) }
            },
            dismissButton = {
                TextButton(onClick = { confirmReset = false }) { Text(t("Annuler")) }
            },
        )
    }
}
