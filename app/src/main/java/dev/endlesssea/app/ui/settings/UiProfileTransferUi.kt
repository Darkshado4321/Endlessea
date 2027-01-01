package dev.endlesssea.app.ui.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import dev.endlesssea.app.i18n.t
import dev.endlesssea.app.ui.config.UiConfigRepository
import dev.endlesssea.app.ui.config.UiImportPreview
import dev.endlesssea.app.ui.config.UiProfileTransfer
import dev.endlesssea.app.ui.styles.StyleFamilies
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * §es-024 — import/export d'un profil d'interface `.esui.json` (UI).
 *
 * Branchement sur l'API cœur [UiProfileTransfer] (pure, sans écriture) :
 *  - export : [UiProfileTransfer.export] du document courant (assaini :
 *    aucun secret, aucune URI de fond) ;
 *  - import : [UiProfileTransfer.previewImport] valide et produit
 *    candidat + config résolue + rapport, **sans rien écrire**; l'UI
 *    montre l'aperçu (actuel → candidat) puis applique ;
 *  - échec d'inspection = candidat absent, aucun changement, message.
 *
 * Reste à brancher côté coordinateur/cœur : une application atomique du
 * document candidat (nom, preset de base, paramètres, charges
 * préservées), p. ex. `UiConfigRepository.applyImportedDocument(candidate)`.
 * En attendant, l'application passe par [UiConfigRepository.setChoice]
 * axe par axe (variantes déjà normalisées/repliées par le cœur) et les
 * sections non appliquées sont listées « ignorées » dans le rapport,
 * honnêtement. L'UI ne duplique aucune validation.
 */
internal class UiProfileTransferAdapter(
    private val repository: UiConfigRepository,
) {
    fun exportJson(): Result<String> = runCatching {
        repository.refreshFromLegacy()
        UiProfileTransfer.export(repository.document.value)
    }

    /** Inspection sans écriture ; échec = erreurs du rapport cœur. */
    fun inspectImport(raw: String): Result<UiImportPreview> {
        val preview = UiProfileTransfer.previewImport(raw)
        return if (preview.isApplicable) {
            Result.success(preview)
        } else {
            Result.failure(
                IllegalArgumentException(
                    preview.report.errors.joinToString(" ; ")
                        .ifBlank { "fichier illisible" },
                ),
            )
        }
    }

    fun applyImport(preview: UiImportPreview): Result<UiProfileImportReport> = runCatching {
        val candidate = preview.candidate ?: error("aucun candidat à appliquer")
        // Tranche 2 (integration) : application atomique du document
        // (choix + parametres + charges preservees + preset de base),
        // deja valide/normalise par le coeur a l'inspection.
        repository.applyImportedDocument(candidate)
        toDisplayReport(preview)
    }

    /** Rapport cœur → lignes d'affichage FR de l'atelier. */
    fun toDisplayReport(preview: UiImportPreview): UiProfileImportReport {
        val report = preview.report
        val candidate = preview.candidate
        val ignored = mutableListOf<String>()
        report.unknownFamilies.forEach {
            ignored += "${workshopFamilyLabel(it)} (famille inconnue, conservée sans effet)"
        }
        report.ignoredKeys.forEach { ignored += it }
        report.strippedSensitiveKeys.forEach {
            ignored += "$it (clé sensible retirée, jamais importée)"
        }
        report.unknownPresetId?.let {
            ignored += "Preset de base inconnu « $it » (conservé, écart non calculé)"
        }
        // Parametres fins, charges preservees et preset de base sont
        // appliques atomiquement (applyImportedDocument) : rien a lister
        // en ignores pour ces sections.
        return UiProfileImportReport(
            applied = report.appliedChoices.toSortedMap().map { (familyId, variantId) ->
                "${workshopFamilyLabel(familyId)} : " +
                    (StyleFamilies.byId(familyId)?.definition(variantId)?.label ?: variantId)
            },
            fallbacks = report.fallbacks.map {
                "${it.requestedVariant} → ${workshopFamilyLabel(it.familyId)} : " +
                    (StyleFamilies.byId(it.familyId)
                        ?.definition(it.appliedVariant)?.label ?: it.appliedVariant)
            } + report.aliasesResolved.map {
                "${it.fromVariant} → ${workshopFamilyLabel(it.familyId)} : " +
                    (StyleFamilies.byId(it.familyId)
                        ?.definition(it.toVariant)?.label ?: it.toVariant) +
                    " (ancien nom)"
            },
            ignored = ignored,
            errors = report.errors,
        )
    }
}

@Composable
internal fun UiProfileTransferCard() {
    val context = LocalContext.current
    val repository = rememberUiConfigRepository()
    val resolved by repository.resolved.collectAsStateWithLifecycle()
    val port = remember(repository) { UiProfileTransferAdapter(repository) }
    val scope = rememberCoroutineScope()

    var candidate by remember { mutableStateOf<UiImportPreview?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    var lastReport by remember { mutableStateOf<UiProfileImportReport?>(null) }
    val lastReportLines = lastReport?.let(::formatUiProfileImportReport).orEmpty()
    var visibleLastReportLines by remember(lastReport) {
        mutableStateOf(minOf(12, lastReportLines.size))
    }
    val previewReportLines = candidate?.let { preview ->
        formatUiProfileImportReport(port.toDisplayReport(preview))
    }.orEmpty()
    var visiblePreviewReportLines by remember(candidate) {
        mutableStateOf(minOf(12, previewReportLines.size))
    }

    val maxKio = UiProfileTransfer.MAX_BYTES / 1024

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val result = withContext(Dispatchers.IO) {
                    port.exportJson().mapCatching { payload ->
                        context.contentResolver.openOutputStream(uri)?.use {
                            it.write(payload.toByteArray(Charsets.UTF_8))
                        } ?: error("flux introuvable")
                    }
                }
                message = result.fold(
                    onSuccess = { "Profil d'interface exporté (.esui.json)" },
                    onFailure = { "Export impossible : ${it.message ?: "erreur inconnue"}" },
                )
            }
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val result = withContext(Dispatchers.IO) {
                    runCatching {
                        val bytes = context.contentResolver.openInputStream(uri)?.use { input ->
                            val buf = input.readNBytes(
                                UiProfileTransfer.MAX_BYTES + 1,
                            )
                            require(buf.size <= UiProfileTransfer.MAX_BYTES) {
                                "Fichier trop volumineux (> $maxKio Kio)"
                            }
                            buf
                        } ?: error("Fichier illisible")
                        String(bytes, Charsets.UTF_8)
                    }.mapCatching { raw -> port.inspectImport(raw).getOrThrow() }
                }
                result.fold(
                    onSuccess = {
                        candidate = it
                        message = null
                    },
                    onFailure = {
                        // Échec = aucun changement, message clair.
                        candidate = null
                        message = "Import refusé, rien n'a été modifié : " +
                            (it.message ?: "fichier illisible")
                    },
                )
            }
        }
    }

    SettingsSectionTitle("Profil d'interface (.esui.json)")
    SettingsGlassCard(Modifier.testTag("ui_profile_transfer_card")) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                t(
                    "Exportez votre interface (familles de styles et variantes) " +
                        "dans un fichier, ou importez celle d'un autre appareil. " +
                        "Aperçu avant application ; variante inconnue = repli " +
                        "sur le défaut de sa famille, signalé dans le rapport. " +
                        "Aucun secret, aucune image de fond dans le fichier.",
                ) + " " + t("Taille maximale :") + " $maxKio Kio.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = { exportLauncher.launch("endlesssea-interface.esui.json") },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("ui_profile_export_button"),
                ) {
                    Text(t("Exporter…"))
                }
                OutlinedButton(
                    onClick = {
                        importLauncher.launch(
                            arrayOf("application/json", "text/plain", "*/*"),
                        )
                    },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("ui_profile_import_button"),
                ) {
                    Text(t("Importer…"))
                }
            }
            message?.let {
                Text(
                    t(it),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.testTag("ui_profile_transfer_message"),
                )
            }
            lastReport?.let { report ->
                Column(
                    Modifier.testTag("ui_profile_import_report"),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        t("Rapport du dernier import"),
                        style = MaterialTheme.typography.labelMedium,
                    )
                    lastReportLines.take(visibleLastReportLines).forEach { line ->
                        Text(
                            t(line),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (visibleLastReportLines < lastReportLines.size) {
                        TextButton(
                            onClick = {
                                visibleLastReportLines = (visibleLastReportLines + 12)
                                    .coerceAtMost(lastReportLines.size)
                            },
                            modifier = Modifier.fillMaxWidth()
                                .testTag("ui_profile_report_show_more"),
                        ) {
                            Text(t("Afficher la suite") +
                                " (${lastReportLines.size - visibleLastReportLines})")
                        }
                    }
                }
            }
        }
    }

    candidate?.let { pending ->
        AlertDialog(
            onDismissRequest = { candidate = null },
            title = {
                Text(
                    t("Importer ce profil d'interface ?") +
                        pending.candidate?.name?.takeIf { it.isNotBlank() }?.let { " — $it" } ?: "",
                )
            },
            text = {
                Column(
                    Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        t("Aperçu avant application — actuel → candidat :"),
                        style = MaterialTheme.typography.labelMedium,
                    )
                    if (pending.candidate?.choices.isNullOrEmpty()) {
                        Text(
                            t("Aucun axe dans ce fichier."),
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    pending.candidate?.choices.orEmpty().toSortedMap().forEach { (familyId, variantId) ->
                        val family = StyleFamilies.byId(familyId)
                        val currentLabel = family
                            ?.definition(resolved[familyId])?.label
                            ?: (resolved[familyId] ?: "—")
                        val candidateLabel = family
                            ?.definition(variantId)?.label ?: variantId
                        Text(
                            "${t(workshopFamilyLabel(familyId))} : " +
                                "${t(currentLabel)} → ${t(candidateLabel)}",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    previewReportLines.take(visiblePreviewReportLines).forEach { line ->
                        Text(
                            t(line),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (visiblePreviewReportLines < previewReportLines.size) {
                        TextButton(
                            onClick = {
                                visiblePreviewReportLines = (visiblePreviewReportLines + 12)
                                    .coerceAtMost(previewReportLines.size)
                            },
                            modifier = Modifier.fillMaxWidth()
                                .testTag("ui_profile_preview_report_show_more"),
                        ) {
                            Text(t("Afficher la suite") +
                                " (${previewReportLines.size - visiblePreviewReportLines})")
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val result = port.applyImport(pending)
                        candidate = null
                        result.fold(
                            onSuccess = {
                                lastReport = it
                                message = "Profil d'interface importé"
                            },
                            onFailure = {
                                message = "Import impossible, rien n'a été modifié : " +
                                    (it.message ?: "erreur inconnue")
                            },
                        )
                    },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("ui_profile_import_apply"),
                ) {
                    Text(t("Appliquer"))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { candidate = null },
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Text(t("Annuler"))
                }
            },
        )
    }
}
