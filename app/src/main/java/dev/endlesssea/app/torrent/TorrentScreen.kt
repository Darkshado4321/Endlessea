package dev.endlesssea.app.torrent

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.endlesssea.app.i18n.t
import dev.endlesssea.core.net.readBoundedBytes
import dev.endlesssea.core.diag.DiagnosticRedactor
import dev.endlesssea.app.ui.components.EsButton
import dev.endlesssea.app.ui.components.EsButtonRole
import dev.endlesssea.app.ui.components.EsConfirmDialog
import dev.endlesssea.app.ui.components.EsFeedbackHost
import dev.endlesssea.app.ui.components.EsFeedbackKind
import dev.endlesssea.app.ui.components.EsIconButton
import dev.endlesssea.app.ui.components.GlassCard
import dev.endlesssea.app.ui.components.rememberEsFeedbackController
import dev.endlesssea.app.ui.downloads.DownloadsUi15Logic
import dev.endlesssea.extensions.api.model.Quality
import dev.endlesssea.extensions.api.model.StreamType
import dev.endlesssea.extensions.api.model.VideoLink
import java.io.File

@Composable
fun TorrentScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences(dev.endlesssea.app.PrefsFiles.FILE, android.content.Context.MODE_PRIVATE) }
    var acknowledged by remember { mutableStateOf(prefs.getBoolean("torrent_ack", false)) }
    var rights by remember { mutableStateOf(false) }
    var risks by remember { mutableStateOf(false) }
    var mobile by remember { mutableStateOf(false) }
    var magnet by remember { mutableStateOf("") }
    val state by TorrentHub.state.collectAsStateWithLifecycle()
    val feedback = rememberEsFeedbackController()
    var stopConfirm by remember { mutableStateOf(false) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val dest = File(context.cacheDir, "incoming.torrent")
        // Copie bornée (8 Mio, comme parseTorrent) et erreur visible :
        // avant, copyTo sans plafond, échec d'analyse avalé, et service
        // démarré quand même sur un fichier invalide.
        val parsed = runCatching {
            val bytes = context.contentResolver.openInputStream(uri)?.use { input ->
                readBoundedBytes(input, TorrentLimits.TORRENT_FILE_MAX_BYTES)
            } ?: error("Fichier illisible")
            dest.writeBytes(bytes)
            parseTorrent(bytes)
        }
        parsed.fold(
            onSuccess = { meta ->
                val hosts = hostsOf(meta.trackers + meta.webSeeds)
                feedback.show(if (hosts.isEmpty()) t("Torrent sans tracker HTTP/UDP") else t("Trackers") + " : ${hosts.take(3).joinToString()}", EsFeedbackKind.Success)
                TorrentService.start(context, null, dest.absolutePath, mobile)
            },
            onFailure = { err ->
                feedback.show(
                    DiagnosticRedactor.redactMessage(err.message).ifBlank { t("Fichier .torrent illisible") },
                    EsFeedbackKind.Error,
                )
            },
        )
    }

    Column(Modifier.fillMaxSize()) {
        GlassCard(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
            cornerRadius = 22.dp,
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                EsIconButton(
                    icon = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = t("Retour"),
                    onClick = onBack,
                    modifier = Modifier.testTag("torrent_back_button"),
                )
                Icon(Icons.Filled.CloudDownload, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(8.dp))
                Text(
                    t("Torrent personnel"),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (!acknowledged) {
                GlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    cornerRadius = 22.dp,
                    contentPadding = PaddingValues(16.dp),
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(t("Avant d'ajouter un torrent"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(t("N'ajoute que des fichiers que tu as le droit de copier. Un torrent peut contenir une œuvre protégée : EndlessSea ne cherche aucun catalogue et n'ajoute aucun site."), style = MaterialTheme.typography.bodyMedium)
                        Text(t("Un torrent peut aussi contenir un logiciel indésirable. Les fichiers qui ne sont pas des vidéos ne sont pas ouverts."), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(t("Ton adresse IP est visible des pairs et des trackers. Ce n'est pas un mode anonyme. Le transfert consomme du disque, de la batterie et des données."), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                                .clickable { rights = !rights }
                                .padding(vertical = 4.dp),
                        ) {
                            Checkbox(rights, { rights = it }, modifier = Modifier.testTag("torrent_ack_rights"))
                            Text(t("Je ne télécharge que ce que j'ai le droit de copier"), modifier = Modifier.weight(1f))
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                                .clickable { risks = !risks }
                                .padding(vertical = 4.dp),
                        ) {
                            Checkbox(risks, { risks = it }, modifier = Modifier.testTag("torrent_ack_risks"))
                            Text(t("Je connais les risques de fichiers, d'adresse IP et d'espace disque"), modifier = Modifier.weight(1f))
                        }
                        EsButton(
                            label = t("Continuer"),
                            onClick = {
                                prefs.edit().putBoolean("torrent_ack", true).apply()
                                acknowledged = true
                            },
                            enabled = rights && risks,
                            disabledReason = if (rights && risks) null
                            else t("Coche les deux confirmations pour continuer"),
                            role = EsButtonRole.Primary,
                            modifier = Modifier.fillMaxWidth().testTag("torrent_continue_button"),
                        )
                    }
                }
                return@Column
            }

            GlassCard(
                modifier = Modifier.fillMaxWidth(),
                cornerRadius = 22.dp,
                contentPadding = PaddingValues(14.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        t("Colle un magnet ou importe un fichier .torrent que tu possèdes déjà. Rien n'est recherché pour toi."),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedTextField(
                        value = magnet,
                        onValueChange = { magnet = it },
                        modifier = Modifier.fillMaxWidth().testTag("torrent_magnet_input"),
                        label = { Text(t("Lien magnet")) },
                        shape = RoundedCornerShape(16.dp),
                        minLines = 2,
                    )
                    Text(
                        t(DownloadsUi15Logic.magnetHint(magnet)),
                        style = MaterialTheme.typography.bodySmall,
                        color = if (DownloadsUi15Logic.magnetState(magnet) ==
                            DownloadsUi15Logic.MagnetState.INVALID
                        ) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.testTag("torrent_magnet_hint"),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        EsButton(
                            onClick = {
                                runCatching { parseMagnet(magnet) }.onSuccess {
                                    TorrentService.start(context, magnet.trim(), null, mobile)
                                }.onFailure {
                                    feedback.show(DiagnosticRedactor.redactMessage(it.message).ifBlank { t("Magnet illisible") }, EsFeedbackKind.Error)
                                }
                            },
                            label = t("Télécharger le magnet"),
                            enabled = DownloadsUi15Logic.magnetState(magnet) ==
                                DownloadsUi15Logic.MagnetState.VALID,
                            disabledReason = if (DownloadsUi15Logic.magnetState(magnet) ==
                                DownloadsUi15Logic.MagnetState.VALID
                            ) {
                                null
                            } else {
                                t("Magnet complet requis")
                            },
                            role = EsButtonRole.Primary,
                            modifier = Modifier.weight(1f).testTag("torrent_magnet_button"),
                        )
                        EsButton(
                            label = t("Coller"),
                            onClick = {
                                val clip = context.getSystemService(android.content.ClipboardManager::class.java)
                                val text = clip?.primaryClip?.takeIf { it.itemCount > 0 }
                                    ?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
                                if (text.isBlank()) {
                                    feedback.show(t("Presse-papiers vide."), EsFeedbackKind.Error)
                                } else {
                                    magnet = text.trim()
                                }
                            },
                            role = EsButtonRole.Secondary,
                            modifier = Modifier.testTag("torrent_paste_button"),
                        )
                        EsButton(
                            label = t("Fichier .torrent"),
                            onClick = { picker.launch(arrayOf("*/*")) },
                            role = EsButtonRole.Secondary,
                            modifier = Modifier.testTag("torrent_file_button"),
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth().clickable { mobile = !mobile }
                            .padding(vertical = 4.dp),
                    ) {
                        Checkbox(mobile, { mobile = it }, modifier = Modifier.testTag("torrent_mobile_checkbox"))
                        Text(t("Autoriser hors Wi-Fi"), modifier = Modifier.weight(1f))
                    }
                    Text(
                        t("Destination : dossier interne de l'app. Les vidéos terminées " +
                            "apparaissent ci-dessous, lisibles hors ligne."),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            GlassCard(
                modifier = Modifier.fillMaxWidth(),
                cornerRadius = 20.dp,
                contentPadding = PaddingValues(14.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (state.totalBytes > 0) {
                        LinearProgressIndicator(
                            progress = { state.doneBytes.toFloat() / state.totalBytes.coerceAtLeast(1) },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    Text(
                        state.error ?: buildString {
                            append(state.phase)
                            if (state.totalBytes > 0) {
                                append(" · ${(state.doneBytes * 100 / state.totalBytes.coerceAtLeast(1))} %")
                                append(" · ${state.doneBytes / (1024 * 1024)} / ${state.totalBytes / (1024 * 1024)} Mo")
                            }
                            if (state.peers > 0) append(" · ${state.peers} " + t("pairs"))
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (state.error != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                    )
                    state.warnings.forEach {
                        Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    }
                    if (state.phase != "En attente") {
                        EsButton(
                            label = t("Arrêter le torrent"),
                            onClick = { stopConfirm = true },
                            role = EsButtonRole.Danger,
                            modifier = Modifier.testTag("torrent_stop_button"),
                        )
                    }
                }
            }

            state.videos.forEach { file ->
                GlassCard(
                    modifier = Modifier.fillMaxWidth().clickable { playTorrentVideo(context, file) },
                    cornerRadius = 16.dp,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                ) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(file.name, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                t("Prêt hors ligne") + " · ${file.length() / (1024 * 1024)} Mo",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                        EsButton(
                            label = t("Lire"),
                            icon = Icons.Filled.PlayArrow,
                            onClick = { playTorrentVideo(context, file) },
                            role = EsButtonRole.Primary,
                            modifier = Modifier.testTag("torrent_play_${file.name}"),
                        )
                    }
                }
            }
        }
    }
    if (stopConfirm) {
        EsConfirmDialog(
            title = t("Arrêter le torrent ?"),
            message = t("Le transfert s'arrête. Les fichiers déjà reçus restent sur l'appareil."),
            confirmLabel = t("Arrêter le torrent"),
            destructive = true,
            onConfirm = {
                TorrentService.stop(context)
                TorrentHub.session?.cancel()
                stopConfirm = false
                feedback.show(t("Torrent arrêté."), EsFeedbackKind.Success)
            },
            onDismiss = { stopConfirm = false },
        )
    }
    EsFeedbackHost(controller = feedback)
}

private fun playTorrentVideo(context: android.content.Context, file: File) {
    val link = VideoLink(file.toURI().toString(), StreamType.DIRECT_FILE, Quality.UNKNOWN, "Torrent")
    dev.endlesssea.app.ui.player.PlayerLaunchStore.resolver = null
    dev.endlesssea.app.ui.player.PlayerLaunchStore.set(file.name, null, file.toURI().toString(), listOf(link), 0)
    dev.endlesssea.app.ui.player.PlayConfirm.request(file.name) {
        context.startActivity(android.content.Intent(context, dev.endlesssea.app.ui.player.PlayerActivity::class.java))
    }
}
