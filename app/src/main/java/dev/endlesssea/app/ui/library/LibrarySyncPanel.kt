package dev.endlesssea.app.ui.library

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.endlesssea.app.data.ForeignBackupImporter
import dev.endlesssea.app.data.SyncCoordinator
import dev.endlesssea.app.data.SyncLogic
import dev.endlesssea.app.i18n.t
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

/**
 * §p6-sync/backup (ES-143/144/207) — panneau « Synchronisation et import »,
 * atteignable depuis la bibliothèque :
 *  - sync par fichier choisi (SAF) et WebDAV de l'utilisateur, contenu
 *    toujours chiffré avant envoi, conflit présenté (fusion proposée,
 *    écrasement seulement explicite) ;
 *  - import de sauvegardes tierces lisibles avec aperçu (doublons,
 *    entrées de lecture ignorées comptées) avant fusion ;
 *  - opt-in Watch Next TV.
 */
@HiltViewModel
class LibrarySyncViewModel @Inject constructor(
    val sync: SyncCoordinator,
    val foreignImporter: ForeignBackupImporter,
) : ViewModel()

@Composable
fun LibrarySyncPanel(
    viewModel: LibrarySyncViewModel =
        androidx.hilt.navigation.compose.hiltViewModel(),
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var message by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var syncPassword by remember { mutableStateOf("") }
    var config by remember { mutableStateOf(viewModel.sync.config()) }
    var webDavUrl by remember { mutableStateOf(config.webDavUrl.orEmpty()) }
    var webDavUser by remember { mutableStateOf(config.webDavUsername.orEmpty()) }
    var webDavPassword by remember { mutableStateOf("") }
    var conflict by remember { mutableStateOf<SyncCoordinator.Check?>(null) }
    var foreignPreview by remember {
        mutableStateOf<Pair<String, String>?>(null) // raw to résumé
    }
    var watchNext by remember {
        mutableStateOf(dev.endlesssea.app.appwidget.WatchNextPublisher.isEnabled(context))
    }

    fun run(block: suspend () -> String) {
        if (busy) return
        busy = true
        scope.launch {
            message = runCatching { block() }
                .getOrElse { "Échec : ${it.message ?: "erreur inconnue"}" }
            config = viewModel.sync.config()
            busy = false
        }
    }

    fun checkThen(target: SyncCoordinator.Target) {
        run {
            val check = viewModel.sync.check(target, syncPassword).getOrThrow()
            when (check.decision) {
                SyncLogic.Decision.UP_TO_DATE -> "Déjà à jour des deux côtés"
                SyncLogic.Decision.PUSH, SyncLogic.Decision.FIRST_PUSH ->
                    viewModel.sync.push(target, syncPassword).getOrThrow()
                SyncLogic.Decision.PULL ->
                    viewModel.sync.pull(target, syncPassword, replace = false).getOrThrow()
                SyncLogic.Decision.CONFLICT,
                SyncLogic.Decision.FIRST_PULL_CHOICE,
                -> {
                    conflict = check
                    "Conflit : les deux côtés ont changé. Choisissez ci-dessous, " +
                        "rien n'a été écrasé."
                }
            }
        }
    }

    val safCreate = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or
                        Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
                )
            }
            viewModel.sync.setSafUri(uri.toString())
            config = viewModel.sync.config()
            message = "Fichier de synchronisation choisi"
        }
    }
    val safOpen = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or
                        Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
                )
            }
            viewModel.sync.setSafUri(uri.toString())
            config = viewModel.sync.config()
            message = "Fichier de synchronisation choisi"
        }
    }
    val foreignOpen = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            run {
                val raw = withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        val bytes = input.readBytes()
                        require(bytes.size <= 20L * 1024 * 1024) {
                            "Fichier trop volumineux (> 20 Mio)"
                        }
                        bytes.toString(Charsets.UTF_8)
                    } ?: error("Fichier illisible")
                }
                val (preview, plan) = viewModel.foreignImporter.preview(raw)
                foreignPreview = raw to buildString {
                    append("${preview.format.label} : ${preview.importableCount} titre(s) vidéo")
                    append(" · ${plan.toCreate.size} nouveau(x)")
                    append(" · ${plan.toMerge.size} déjà présent(s) (fusion)")
                    if (preview.internalDuplicates > 0) {
                        append(" · ${preview.internalDuplicates} doublon(s) interne(s) fusionné(s)")
                    }
                    if (preview.mangaIgnored > 0) {
                        append(
                            " · ${preview.mangaIgnored} entrée(s) de lecture ignorée(s)",
                        )
                    }
                    if (preview.unreadable > 0) {
                        append(" · ${preview.unreadable} illisible(s)")
                    }
                }
                "Aperçu prêt : confirmez la fusion ci-dessous"
            }
        }
    }

    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            t("Synchronisation et import"),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
        )
        Text(
            t(
                "Aucun serveur EndlessSea : le contenu part chiffré vers votre " +
                    "fichier ou votre serveur WebDAV, avec votre mot de passe. " +
                    "Un conflit est présenté, jamais écrasé en silence.",
            ),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        message?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
        OutlinedTextField(
            value = syncPassword,
            onValueChange = { syncPassword = it },
            label = { Text(t("Mot de passe de synchronisation (chiffrement)")) },
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            modifier = Modifier.fillMaxWidth().testTag("sync_password"),
        )

        Text(t("Fichier choisi (SAF)"), fontWeight = FontWeight.SemiBold)
        Text(
            if (config.safUri == null) {
                t("Aucun fichier choisi")
            } else {
                t("Fichier configuré")
            },
            style = MaterialTheme.typography.bodySmall,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = { safCreate.launch("endlesssea_sync.json") },
                enabled = !busy,
            ) { Text(t("Créer le fichier")) }
            OutlinedButton(
                onClick = { safOpen.launch(arrayOf("application/json", "*/*")) },
                enabled = !busy,
            ) { Text(t("Choisir un fichier")) }
        }
        Button(
            onClick = { checkThen(SyncCoordinator.Target.SAF_FILE) },
            enabled = !busy && config.safUri != null && syncPassword.isNotBlank(),
            modifier = Modifier.testTag("sync_saf_now"),
        ) { Text(t("Synchroniser avec le fichier")) }

        Text(t("Serveur WebDAV (le vôtre, HTTPS)"), fontWeight = FontWeight.SemiBold)
        OutlinedTextField(
            value = webDavUrl,
            onValueChange = { webDavUrl = it },
            label = { Text(t("URL du fichier WebDAV")) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("sync_webdav_url"),
        )
        OutlinedTextField(
            value = webDavUser,
            onValueChange = { webDavUser = it },
            label = { Text(t("Identifiant WebDAV")) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = webDavPassword,
            onValueChange = { webDavPassword = it },
            label = {
                Text(
                    t(
                        if (config.hasWebDavPassword) {
                            "Mot de passe WebDAV (au coffre, vide = inchangé)"
                        } else {
                            "Mot de passe WebDAV (stocké au coffre)"
                        },
                    ),
                )
            },
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            modifier = Modifier.fillMaxWidth(),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                enabled = !busy && webDavUrl.isNotBlank(),
                onClick = {
                    val result = viewModel.sync.setWebDav(
                        webDavUrl,
                        webDavUser,
                        webDavPassword.takeIf { it.isNotEmpty() },
                    )
                    message = result.fold(
                        onSuccess = { "WebDAV configuré (mot de passe au coffre)" },
                        onFailure = { "Échec : ${it.message}" },
                    )
                    webDavPassword = ""
                    config = viewModel.sync.config()
                },
            ) { Text(t("Enregistrer WebDAV")) }
            if (config.webDavUrl != null) {
                TextButton(
                    enabled = !busy,
                    onClick = {
                        viewModel.sync.clearWebDav()
                        config = viewModel.sync.config()
                        message = "Configuration WebDAV retirée"
                    },
                ) { Text(t("Retirer")) }
            }
        }
        Button(
            onClick = { checkThen(SyncCoordinator.Target.WEBDAV) },
            enabled = !busy && config.webDavUrl != null && syncPassword.isNotBlank(),
            modifier = Modifier.testTag("sync_webdav_now"),
        ) { Text(t("Synchroniser avec WebDAV")) }

        Text(t("Importer une autre application"), fontWeight = FontWeight.SemiBold)
        Text(
            t(
                "Formats lisibles : export XML de suivi, JSON de suivi, " +
                    "sauvegarde JSON de bibliothèque, JSON/CSV générique. Les " +
                    "entrées de lecture sont ignorées et comptées. Aperçu " +
                    "avant fusion dans le profil actif.",
            ),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        OutlinedButton(
            onClick = {
                foreignOpen.launch(
                    arrayOf("application/json", "text/xml", "text/csv", "text/plain", "*/*"),
                )
            },
            enabled = !busy,
            modifier = Modifier.testTag("foreign_import_open"),
        ) { Text(t("Choisir un fichier à importer")) }

        Row(
            Modifier.fillMaxWidth().padding(top = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(t("Watch Next (Android TV)"))
                Text(
                    t("Publie « Reprendre » sur le lanceur TV. Profil protégé = rien de publié."),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(
                checked = watchNext,
                onCheckedChange = { enabled ->
                    watchNext = enabled
                    dev.endlesssea.app.appwidget.WatchNextPublisher
                        .setEnabled(context, enabled)
                },
            )
        }
        Text(
            t(
                "Widgets écran d'accueil : ajoutez « Reprendre » ou « Nouveaux " +
                    "épisodes » depuis le lanceur ; ils suivent le profil actif " +
                    "et respectent son code PIN.",
            ),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }

    conflict?.let { check ->
        AlertDialog(
            onDismissRequest = { conflict = null },
            title = { Text(t("Conflit de synchronisation")) },
            text = {
                Text(
                    "Le contenu distant et cet appareil ont tous deux changé " +
                        "depuis la dernière synchronisation" +
                        (check.remotePreview?.let { preview ->
                            " (distant : ${preview.libraryCount} titre(s), " +
                                "${preview.historyCount} progression(s))"
                        } ?: "") +
                        ". La fusion sans perte est recommandée ; " +
                        "l'écrasement n'a lieu que sur votre choix explicite.",
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val target = check.target
                        conflict = null
                        run {
                            val pulled = viewModel.sync.pull(
                                target, syncPassword, replace = false,
                            ).getOrThrow()
                            val pushed = viewModel.sync.push(
                                target, syncPassword, force = true,
                            ).getOrThrow()
                            "$pulled ; $pushed"
                        }
                    },
                ) { Text(t("Fusionner sans perte")) }
            },
            dismissButton = {
                Row {
                    TextButton(
                        onClick = {
                            val target = check.target
                            conflict = null
                            run {
                                viewModel.sync.push(
                                    target, syncPassword, force = true,
                                ).getOrThrow()
                            }
                        },
                    ) { Text(t("Garder cet appareil")) }
                    TextButton(
                        onClick = {
                            val target = check.target
                            conflict = null
                            run {
                                viewModel.sync.pull(
                                    target, syncPassword, replace = true,
                                ).getOrThrow()
                            }
                        },
                    ) { Text(t("Garder le distant")) }
                }
            },
        )
    }

    foreignPreview?.let { (raw, summary) ->
        AlertDialog(
            onDismissRequest = { foreignPreview = null },
            title = { Text(t("Importer dans le profil actif ?")) },
            text = { Text(summary) },
            confirmButton = {
                TextButton(
                    onClick = {
                        foreignPreview = null
                        run {
                            val report = viewModel.foreignImporter.import(raw)
                            "Import ${report.formatLabel} : ${report.created} créé(s), " +
                                "${report.merged} fusionné(s), " +
                                "${report.mangaIgnored} lecture(s) ignorée(s)"
                        }
                    },
                ) { Text(t("Fusionner")) }
            },
            dismissButton = {
                TextButton(onClick = { foreignPreview = null }) { Text(t("Annuler")) }
            },
        )
    }
}
